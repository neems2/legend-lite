design checks
@@seed G
O|1|{"id":"c1","address":{"name":"A1"},"list":[{"name":"L1"},{"name":"L2"}]}
O|2|{"id":"c2"}
O|3|{"id":"c3","address":null,"list":[{"name":"only"}]}
@@model G
###Pure
Class s::Order { id: Integer[1]; customer: s::Customer[1]; }
Class s::Customer { id: String[1]; address: s::Address[0..1]; list: s::Address[*]; }
Class s::Address { name: String[1]; }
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
@@q G there t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.address->isNotEmpty()],['k','a'])
@@q G thereThenValue t::RT
s::Order.all()->project([x|$x.id, x|if($x.customer.address->isNotEmpty(), |$x.customer.address.name, |'none')],['k','a'])
@@q G listSize t::RT
s::Order.all()->project([x|$x.id, x|$x.customer.list->size()],['k','a'])
@@q G lazyBranch t::RT
s::Order.all()->project([x|$x.id, x|if($x.id == 1, |$x.customer.address->toOne().name, |'other')],['k','a'])
@@model J
###Pure
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::A1 { zip: String[1]; own: String[0..1]; }
Class t::A2 { zip: String[1]; own: Boolean[1]; }
Class t::A3 { zip: String[1]; own: Integer[1]; }
Class t::A4 { zip: String[1]; own: String[0..1]; }
###Mapping
Mapping t::M
(
  *t::A1: Pure { ~src s::Loc zip: $src.zip, own: if($src.zip == '2', |$src.inner->toOne().zip, |'other') }
  *t::A2: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->isNotEmpty() }
  *t::A3: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->size() }
  *t::A4: Pure { ~src s::Loc zip: $src.zip, own: if($src.inner->isNotEmpty(), |$src.inner->toOne().zip, |'none') }
)
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1"},{"zip":"2","inner":{"zip":"20"},"kids":[{"zip":"k"}]}]'; } }# ] ]; }
@@q J lazyBranch t::RT
t::A1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q J there t::RT
t::A2.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q J listSize t::RT
t::A3.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q J guardedByHand t::RT
t::A4.all()->project([x|$x.zip, x|$x.own],['zip','o'])
