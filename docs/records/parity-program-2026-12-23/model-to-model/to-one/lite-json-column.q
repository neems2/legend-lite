toOne over a JSON column: the nine forms
@@seed C
O|1|{"id":"c1","home":{"name":"H1","leaf":{"code":"z1"}},"address":{"name":"A1","leaf":{"code":"z"},"@type":"s::Billing","bill":"B1"},"list":[{"name":"L1","leaf":{"code":"q"}},{"name":"L2","leaf":{"code":"q2"}}]}
O|2|{"id":"c2","home":{"name":"H2","leaf":{"code":"z2"}}}
@@model C
###Pure
Class s::Order { id: Integer[1]; customer: s::Customer[1]; }
Class s::Customer { id: String[1]; address: s::Address[0..1]; home: s::Address[1]; list: s::Address[*]; }
Class s::Address { name: String[1]; leaf: s::Leaf[1]; }
Class s::Billing extends s::Address { bill: String[0..1]; }
Class s::Leaf { code: String[1]; }
###ExternalFormat
Binding s::Json { contentType: 'application/json'; modelIncludes: [ s ]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY, CUSTOMER SEMISTRUCTURED) )
###Mapping
Mapping t::M
(
  *s::Order: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID, customer: Binding s::Json : [t::DB]O.CUSTOMER }
)
###Connection
RelationalDatabaseConnection t::Conn { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::Conn ] ]; }
@@q C f1valueSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne().name],['k','a'])
@@q C f2twoStepsSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne().leaf.code],['k','a'])
@@q C f3constSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->map(k|'x')],['k','a'])
@@q C f4typeNameSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->typeName()],['k','a'])
@@q C f4mTypeNameMapSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->map(i|$i->typeName())],['k','a'])
@@q C f5instanceOfOwnSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->instanceOf(s::Address)],['k','a'])
@@q C f5sInstanceOfSubSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->instanceOf(s::Billing)],['k','a'])
@@q C f6matchOwnSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->match([a: s::Address[1]|'own'])],['k','a'])
@@q C f6sMatchSubSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->match([a: s::Billing[1]|'sub', b: s::Address[1]|'adr'])],['k','a'])
@@q C f7castSubPropSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->cast(@s::Billing).bill],['k','a'])
@@q C f7bCastOwnPropSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->toOne()->cast(@s::Billing).name],['k','a'])
@@q C f8mapBeforeSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->map(i|$i.name)->toOne()],['k','a'])
@@q C f9severalSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.list->toOne().name],['k','a'])
@@q C f10valueThenToOneSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address.name->toOne()],['k','a'])
@@q C f11plainSQL t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address.name],['k','a'])
