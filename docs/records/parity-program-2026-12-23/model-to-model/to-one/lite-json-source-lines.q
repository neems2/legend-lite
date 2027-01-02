toOne over a JSON source: the nine forms
@@seed S
O|1
@@model S
###Pure
import s::*;
Class s::Loc { zip: String[1]; inner: s::Mid[0..1]; must: s::Mid[1]; kids: s::Mid[*]; }
Class s::Mid { zip: String[1]; leaf: s::Leaf[1]; opt: s::Leaf[0..1]; }
Class s::SubMid extends s::Mid { extra: String[0..1]; }
Class s::Leaf { code: String[1]; }
Class t::F1 { zip: String[1]; own: String[0..1]; }
Class t::F2 { zip: String[1]; own: String[0..1]; }
Class t::F3 { zip: String[1]; own: String[0..1]; }
Class t::F4 { zip: String[1]; own: String[0..1]; }
Class t::F4m { zip: String[1]; own: String[0..1]; }
Class t::F5 { zip: String[1]; own: Boolean[0..1]; }
Class t::F5s { zip: String[1]; own: Boolean[0..1]; }
Class t::F6 { zip: String[1]; own: String[0..1]; }
Class t::F6s { zip: String[1]; own: String[0..1]; }
Class t::F7 { zip: String[1]; own: String[0..1]; }
Class t::F7b { zip: String[1]; own: String[0..1]; }
Class t::F8 { zip: String[1]; own: String[0..1]; }
Class t::F9 { zip: String[1]; own: String[0..1]; }
Class t::F10 { zip: String[1]; own: String[0..1]; }
Class t::R { id: Integer[1]; }
###Relational
Database t::DB ( Table O (ID INTEGER PRIMARY KEY) )
###Mapping
Mapping t::M
(
  *t::F1: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().zip }
  *t::F2: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne().leaf.code }
  *t::F3: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->map(k|'x') }
  *t::F4: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->typeName() }
  *t::F4m: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->map(i|$i->typeName()) }
  *t::F5: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->instanceOf(s::Mid) }
  *t::F5s: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->instanceOf(s::SubMid) }
  *t::F6: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->match([a: s::Mid[1]|'own']) }
  *t::F6s: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->match([a: s::SubMid[1]|'sub', b: s::Mid[1]|'mid']) }
  *t::F7: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->cast(@s::SubMid).extra }
  *t::F7b: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->toOne()->cast(@s::SubMid).zip }
  *t::F8: Pure { ~src s::Loc zip: $src.zip, own: $src.inner->map(i|$i.zip)->toOne() }
  *t::F9: Pure { ~src s::Loc zip: $src.zip, own: $src.kids->toOne().zip }
  *t::F10: Pure { ~src s::Loc zip: $src.zip, own: $src.inner.zip->toOne() }
  *t::R: Relational { ~mainTable [t::DB]O id: [t::DB]O.ID }
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ], ModelStore: [ json: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,[{"zip":"1","must":{"zip":"m1","leaf":{"code":"l"}}},{"zip":"2","inner":{"zip":"20","leaf":{"code":"l"},"opt":{"code":"o"}},"must":{"zip":"m2","leaf":{"code":"l"},"opt":{"code":"o"}},"kids":[{"zip":"k","leaf":{"code":"l"}},{"zip":"k2","leaf":{"code":"l2"}}]}]'; }}# ] ]; }
@@q S f1valueSQL t::RT
t::F1.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f2twoStepsSQL t::RT
t::F2.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f3constSQL t::RT
t::F3.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f4typeNameSQL t::RT
t::F4.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f4mTypeNameMapSQL t::RT
t::F4m.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f5instanceOfOwnSQL t::RT
t::F5.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f5sInstanceOfSubSQL t::RT
t::F5s.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f6matchOwnSQL t::RT
t::F6.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f6sMatchSubSQL t::RT
t::F6s.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f7castSubPropSQL t::RT
t::F7.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f7bCastOwnPropSQL t::RT
t::F7b.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f8mapBeforeSQL t::RT
t::F8.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f9severalSQL t::RT
t::F9.all()->project([x|$x.zip, x|$x.own],['zip','o'])
@@q S f10valueThenToOneSQL t::RT
t::F10.all()->project([x|$x.zip, x|$x.own],['zip','o'])
