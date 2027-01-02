toOne of a list / an optional object in a line, by what the record holds
@@seed None
O|1
@@model None
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1"}]'; }}# ] ]; }
@@q None kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q None inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@seed Empty
O|1
@@model Empty
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","kids":[],"inner":[]}]'; }}# ] ]; }
@@q Empty kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q Empty inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@seed Null
O|1
@@model Null
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","kids":null,"inner":null}]'; }}# ] ]; }
@@q Null kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q Null inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@seed One
O|1
@@model One
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","kids":[{"zip":"k"}],"inner":[{"zip":"i"}]}]'; }}# ] ]; }
@@q One kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q One inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@seed Two
O|1
@@model Two
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","kids":[{"zip":"k"},{"zip":"k2"}],"inner":[{"zip":"i"},{"zip":"i2"}]}]'; }}# ] ]; }
@@q Two kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q Two inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@seed Bare
O|1
@@model Bare
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","kids":{"zip":"k"},"inner":{"zip":"i"}}]'; }}# ] ]; }
@@q Bare kids t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q Bare inner t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
