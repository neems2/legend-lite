toOne over ordinary tables: an association through an outer join
@@seed T
Person|1|Ann|10
Person|2|Bob|null
Person|3|Cy|99
Firm|10|Acme
Addr|100|1|Main St
Addr|101|1|Side St
Addr|102|2|Elm St
@@model T
###Pure
Class s::Person { id: Integer[1]; name: String[1]; }
Class s::Firm { id: Integer[1]; legalName: String[1]; }
Class s::Addr { id: Integer[1]; street: String[1]; }
Association s::PF { firm: s::Firm[0..1]; staff: s::Person[*]; }
Association s::PA { addresses: s::Addr[*]; owner: s::Person[0..1]; }
###Relational
Database t::DB
(
  Table Person (ID INTEGER PRIMARY KEY, NAME VARCHAR(100), FIRM_ID INTEGER)
  Table Firm (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(100))
  Table Addr (ID INTEGER PRIMARY KEY, PERSON_ID INTEGER, STREET VARCHAR(100))
  Join PF(Person.FIRM_ID = Firm.ID)
  Join PA(Person.ID = Addr.PERSON_ID)
)
###Mapping
Mapping t::M
(
*s::Person: Relational { ~mainTable [t::DB]Person id: [t::DB]Person.ID, name: [t::DB]Person.NAME }
*s::Firm: Relational { ~mainTable [t::DB]Firm id: [t::DB]Firm.ID, legalName: [t::DB]Firm.LEGAL }
*s::Addr: Relational { ~mainTable [t::DB]Addr id: [t::DB]Addr.ID, street: [t::DB]Addr.STREET }
s::PF: Relational { AssociationMapping ( firm: [t::DB]@PF, staff: [t::DB]@PF ) }
s::PA: Relational { AssociationMapping ( addresses: [t::DB]@PA, owner: [t::DB]@PA ) }
)
###Connection
RelationalDatabaseConnection t::Conn { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::Conn ] ]; }
@@q T firmToOneSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.firm->toOne().legalName],['k','a'])
@@q T firmPlainSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.firm.legalName],['k','a'])
@@q T addrToOneSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.addresses->toOne().street],['k','a'])
@@q T addrPlainSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.addresses.street],['k','a'])
@@q T firmValueToOneSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.firm.legalName->toOne()],['k','a'])
@@q T addrValueToOneSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.addresses.street->toOne()],['k','a'])
@@q T firmToOneConstSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.firm->toOne()->map(f|'x')],['k','a'])
@@q T firmToOneFilterSQL t::RT
s::Person.all()->filter(x|$x.firm->toOne().legalName == 'Acme')->project([x|$x.id],['k'])
@@q T firmToOneInstanceOfSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.firm->toOne()->instanceOf(s::Firm)],['k','a'])
@@q T addrToOneMapSQL t::RT
s::Person.all()->project([x|$x.id, x|$x.addresses->map(a|$a.street)->toOne()],['k','a'])
