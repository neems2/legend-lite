Dates held inside a JSON record: the questions put to legend-engine, asked of lite.
@@model Mat
###Pure
Class <<temporal.businesstemporal>> dat::V { name: String[1]; }
Class <<temporal.businesstemporal>> dat::O { name: String[1]; vehicle: dat::V[1]; }
Class <<temporal.businesstemporal>> dat::T { who: String[1]; car: String[1]; }
Class dat::N { who: String[1]; car: String[1]; }
Class dat::L { who: String[1]; cars: String[*]; }
Class dat::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dat::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dat::TO { who: String[1]; vehicle: dat::TV[1]; }
###Mapping
Mapping dat::M (
*dat::T: Pure { ~src dat::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection dat::J { class: dat::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dat::RT { mappings: [dat::M]; connections: [ ModelStore: [ j: dat::J ] ]; }
@@q Mat at dat::RT
dat::T.all(%2020-10-15)->graphFetch(#{dat::T{who, car}}#)->serialize(#{dat::T{who, car}}#)
@@model Matnone
###Pure
Class <<temporal.businesstemporal>> datnone::V { name: String[1]; }
Class <<temporal.businesstemporal>> datnone::O { name: String[1]; vehicle: datnone::V[1]; }
Class <<temporal.businesstemporal>> datnone::T { who: String[1]; car: String[1]; }
Class datnone::N { who: String[1]; car: String[1]; }
Class datnone::L { who: String[1]; cars: String[*]; }
Class datnone::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> datnone::TV { name: String[1]; }
Class <<temporal.businesstemporal>> datnone::TO { who: String[1]; vehicle: datnone::TV[1]; }
###Mapping
Mapping datnone::M (
*datnone::T: Pure { ~src datnone::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection datnone::J { class: datnone::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"}]}]'; }
###Runtime
Runtime datnone::RT { mappings: [datnone::M]; connections: [ ModelStore: [ j: datnone::J ] ]; }
@@q Matnone atnone datnone::RT
datnone::T.all(%2020-10-15)->graphFetch(#{datnone::T{who, car}}#)->serialize(#{datnone::T{who, car}}#)
@@model Mattwo
###Pure
Class <<temporal.businesstemporal>> dattwo::V { name: String[1]; }
Class <<temporal.businesstemporal>> dattwo::O { name: String[1]; vehicle: dattwo::V[1]; }
Class <<temporal.businesstemporal>> dattwo::T { who: String[1]; car: String[1]; }
Class dattwo::N { who: String[1]; car: String[1]; }
Class dattwo::L { who: String[1]; cars: String[*]; }
Class dattwo::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dattwo::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dattwo::TO { who: String[1]; vehicle: dattwo::TV[1]; }
###Mapping
Mapping dattwo::M (
*dattwo::T: Pure { ~src dattwo::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection dattwo::J { class: dattwo::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-15"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dattwo::RT { mappings: [dattwo::M]; connections: [ ModelStore: [ j: dattwo::J ] ]; }
@@q Mattwo attwo dattwo::RT
dattwo::T.all(%2020-10-15)->graphFetch(#{dattwo::T{who, car}}#)->serialize(#{dattwo::T{who, car}}#)
@@model Matplain
###Pure
Class <<temporal.businesstemporal>> datplain::V { name: String[1]; }
Class <<temporal.businesstemporal>> datplain::O { name: String[1]; vehicle: datplain::V[1]; }
Class <<temporal.businesstemporal>> datplain::T { who: String[1]; car: String[1]; }
Class datplain::N { who: String[1]; car: String[1]; }
Class datplain::L { who: String[1]; cars: String[*]; }
Class datplain::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> datplain::TV { name: String[1]; }
Class <<temporal.businesstemporal>> datplain::TO { who: String[1]; vehicle: datplain::TV[1]; }
###Mapping
Mapping datplain::M (
*datplain::T: Pure { ~src datplain::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection datplain::J { class: datplain::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicle":{"name":"P","businessDate":"2020-10-15"}}]'; }
###Runtime
Runtime datplain::RT { mappings: [datplain::M]; connections: [ ModelStore: [ j: datplain::J ] ]; }
@@q Matplain atplain datplain::RT
datplain::T.all(%2020-10-15)->graphFetch(#{datplain::T{who, car}}#)->serialize(#{datplain::T{who, car}}#)
@@model Mrootother
###Pure
Class <<temporal.businesstemporal>> drootother::V { name: String[1]; }
Class <<temporal.businesstemporal>> drootother::O { name: String[1]; vehicle: drootother::V[1]; }
Class <<temporal.businesstemporal>> drootother::T { who: String[1]; car: String[1]; }
Class drootother::N { who: String[1]; car: String[1]; }
Class drootother::L { who: String[1]; cars: String[*]; }
Class drootother::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drootother::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drootother::TO { who: String[1]; vehicle: drootother::TV[1]; }
###Mapping
Mapping drootother::M (
*drootother::T: Pure { ~src drootother::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection drootother::J { class: drootother::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drootother::RT { mappings: [drootother::M]; connections: [ ModelStore: [ j: drootother::J ] ]; }
@@q Mrootother rootother drootother::RT
drootother::T.all(%2020-10-14)->graphFetch(#{drootother::T{who, car}}#)->serialize(#{drootother::T{who, car}}#)
@@model Mrootversions
###Pure
Class <<temporal.businesstemporal>> drootversions::V { name: String[1]; }
Class <<temporal.businesstemporal>> drootversions::O { name: String[1]; vehicle: drootversions::V[1]; }
Class <<temporal.businesstemporal>> drootversions::T { who: String[1]; car: String[1]; }
Class drootversions::N { who: String[1]; car: String[1]; }
Class drootversions::L { who: String[1]; cars: String[*]; }
Class drootversions::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drootversions::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drootversions::TO { who: String[1]; vehicle: drootversions::TV[1]; }
###Mapping
Mapping drootversions::M (
*drootversions::T: Pure { ~src drootversions::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection drootversions::J { class: drootversions::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drootversions::RT { mappings: [drootversions::M]; connections: [ ModelStore: [ j: drootversions::J ] ]; }
@@q Mrootversions rootversions drootversions::RT
drootversions::T.allVersions()->graphFetch(#{drootversions::T{who, car}}#)->serialize(#{drootversions::T{who, car}}#)
@@model Mrootrange
###Pure
Class <<temporal.businesstemporal>> drootrange::V { name: String[1]; }
Class <<temporal.businesstemporal>> drootrange::O { name: String[1]; vehicle: drootrange::V[1]; }
Class <<temporal.businesstemporal>> drootrange::T { who: String[1]; car: String[1]; }
Class drootrange::N { who: String[1]; car: String[1]; }
Class drootrange::L { who: String[1]; cars: String[*]; }
Class drootrange::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drootrange::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drootrange::TO { who: String[1]; vehicle: drootrange::TV[1]; }
###Mapping
Mapping drootrange::M (
*drootrange::T: Pure { ~src drootrange::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection drootrange::J { class: drootrange::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drootrange::RT { mappings: [drootrange::M]; connections: [ ModelStore: [ j: drootrange::J ] ]; }
@@q Mrootrange rootrange drootrange::RT
drootrange::T.allVersionsInRange(%2020-10-15, %2020-10-31)->graphFetch(#{drootrange::T{who, car}}#)->serialize(#{drootrange::T{who, car}}#)
@@model Mrootdate
###Pure
Class <<temporal.businesstemporal>> drootdate::V { name: String[1]; }
Class <<temporal.businesstemporal>> drootdate::O { name: String[1]; vehicle: drootdate::V[1]; }
Class <<temporal.businesstemporal>> drootdate::T { who: String[1]; car: String[1]; }
Class drootdate::N { who: String[1]; car: String[1]; }
Class drootdate::L { who: String[1]; cars: String[*]; }
Class drootdate::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drootdate::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drootdate::TO { who: String[1]; vehicle: drootdate::TV[1]; }
###Mapping
Mapping drootdate::M (
*drootdate::T: Pure { ~src drootdate::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection drootdate::J { class: drootdate::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drootdate::RT { mappings: [drootdate::M]; connections: [ ModelStore: [ j: drootdate::J ] ]; }
@@q Mrootdate rootdate drootdate::RT
drootdate::T.all(%2020-10-14)->graphFetch(#{drootdate::T{who, businessDate}}#)->serialize(#{drootdate::T{who, businessDate}}#)
@@model Mown
###Pure
Class <<temporal.businesstemporal>> down::V { name: String[1]; }
Class <<temporal.businesstemporal>> down::O { name: String[1]; vehicle: down::V[1]; }
Class <<temporal.businesstemporal>> down::T { who: String[1]; car: String[1]; }
Class down::N { who: String[1]; car: String[1]; }
Class down::L { who: String[1]; cars: String[*]; }
Class down::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> down::TV { name: String[1]; }
Class <<temporal.businesstemporal>> down::TO { who: String[1]; vehicle: down::TV[1]; }
###Mapping
Mapping down::M (
*down::T: Pure { ~src down::O who: $src.name, car: $src.vehicle.name }
)
###Connection
JsonModelConnection down::J { class: down::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime down::RT { mappings: [down::M]; connections: [ ModelStore: [ j: down::J ] ]; }
@@q Mown own down::RT
down::T.all(%2020-10-15)->graphFetch(#{down::T{who, car}}#)->serialize(#{down::T{who, car}}#)
@@model Mundated
###Pure
Class <<temporal.businesstemporal>> dundated::V { name: String[1]; }
Class <<temporal.businesstemporal>> dundated::O { name: String[1]; vehicle: dundated::V[1]; }
Class <<temporal.businesstemporal>> dundated::T { who: String[1]; car: String[1]; }
Class dundated::N { who: String[1]; car: String[1]; }
Class dundated::L { who: String[1]; cars: String[*]; }
Class dundated::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dundated::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dundated::TO { who: String[1]; vehicle: dundated::TV[1]; }
###Mapping
Mapping dundated::M (
*dundated::N: Pure { ~src dundated::O who: $src.name, car: $src.vehicle(%2020-10-15).name }
)
###Connection
JsonModelConnection dundated::J { class: dundated::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dundated::RT { mappings: [dundated::M]; connections: [ ModelStore: [ j: dundated::J ] ]; }
@@q Mundated undated dundated::RT
dundated::N.all()->graphFetch(#{dundated::N{who, car}}#)->serialize(#{dundated::N{who, car}}#)
@@model Mversions
###Pure
Class <<temporal.businesstemporal>> dversions::V { name: String[1]; }
Class <<temporal.businesstemporal>> dversions::O { name: String[1]; vehicle: dversions::V[1]; }
Class <<temporal.businesstemporal>> dversions::T { who: String[1]; car: String[1]; }
Class dversions::N { who: String[1]; car: String[1]; }
Class dversions::L { who: String[1]; cars: String[*]; }
Class dversions::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dversions::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dversions::TO { who: String[1]; vehicle: dversions::TV[1]; }
###Mapping
Mapping dversions::M (
*dversions::L: Pure { ~src dversions::O who: $src.name, cars: $src.vehicleAllVersions.name }
)
###Connection
JsonModelConnection dversions::J { class: dversions::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dversions::RT { mappings: [dversions::M]; connections: [ ModelStore: [ j: dversions::J ] ]; }
@@q Mversions versions dversions::RT
dversions::L.all()->graphFetch(#{dversions::L{who, cars}}#)->serialize(#{dversions::L{who, cars}}#)
@@model Mrange
###Pure
Class <<temporal.businesstemporal>> drange::V { name: String[1]; }
Class <<temporal.businesstemporal>> drange::O { name: String[1]; vehicle: drange::V[1]; }
Class <<temporal.businesstemporal>> drange::T { who: String[1]; car: String[1]; }
Class drange::N { who: String[1]; car: String[1]; }
Class drange::L { who: String[1]; cars: String[*]; }
Class drange::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drange::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drange::TO { who: String[1]; vehicle: drange::TV[1]; }
###Mapping
Mapping drange::M (
*drange::L: Pure { ~src drange::O who: $src.name, cars: $src.vehicleAllVersionsInRange(%2020-10-14, %2020-10-15).name }
)
###Connection
JsonModelConnection drange::J { class: drange::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drange::RT { mappings: [drange::M]; connections: [ ModelStore: [ j: drange::J ] ]; }
@@q Mrange range drange::RT
drange::L.all()->graphFetch(#{drange::L{who, cars}}#)->serialize(#{drange::L{who, cars}}#)
@@model Mrangelate
###Pure
Class <<temporal.businesstemporal>> drangelate::V { name: String[1]; }
Class <<temporal.businesstemporal>> drangelate::O { name: String[1]; vehicle: drangelate::V[1]; }
Class <<temporal.businesstemporal>> drangelate::T { who: String[1]; car: String[1]; }
Class drangelate::N { who: String[1]; car: String[1]; }
Class drangelate::L { who: String[1]; cars: String[*]; }
Class drangelate::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> drangelate::TV { name: String[1]; }
Class <<temporal.businesstemporal>> drangelate::TO { who: String[1]; vehicle: drangelate::TV[1]; }
###Mapping
Mapping drangelate::M (
*drangelate::L: Pure { ~src drangelate::O who: $src.name, cars: $src.vehicleAllVersionsInRange(%2020-10-15, %2020-10-31).name }
)
###Connection
JsonModelConnection drangelate::J { class: drangelate::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime drangelate::RT { mappings: [drangelate::M]; connections: [ ModelStore: [ j: drangelate::J ] ]; }
@@q Mrangelate rangelate drangelate::RT
drangelate::L.all()->graphFetch(#{drangelate::L{who, cars}}#)->serialize(#{drangelate::L{who, cars}}#)
@@model Msrcdate
###Pure
Class <<temporal.businesstemporal>> dsrcdate::V { name: String[1]; }
Class <<temporal.businesstemporal>> dsrcdate::O { name: String[1]; vehicle: dsrcdate::V[1]; }
Class <<temporal.businesstemporal>> dsrcdate::T { who: String[1]; car: String[1]; }
Class dsrcdate::N { who: String[1]; car: String[1]; }
Class dsrcdate::L { who: String[1]; cars: String[*]; }
Class dsrcdate::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dsrcdate::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dsrcdate::TO { who: String[1]; vehicle: dsrcdate::TV[1]; }
###Mapping
Mapping dsrcdate::M (
*dsrcdate::D: Pure { ~src dsrcdate::O who: $src.name, on: $src.businessDate }
)
###Connection
JsonModelConnection dsrcdate::J { class: dsrcdate::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]},{"businessDate":"2020-10-14","name":"Old","vehicleAllVersions":[{"name":"C","businessDate":"2020-10-14"},{"name":"D","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dsrcdate::RT { mappings: [dsrcdate::M]; connections: [ ModelStore: [ j: dsrcdate::J ] ]; }
@@q Msrcdate srcdate dsrcdate::RT
dsrcdate::D.all()->graphFetch(#{dsrcdate::D{who, on}}#)->serialize(#{dsrcdate::D{who, on}}#)
@@model Mnested
###Pure
Class <<temporal.businesstemporal>> dnested::V { name: String[1]; }
Class <<temporal.businesstemporal>> dnested::O { name: String[1]; vehicle: dnested::V[1]; }
Class <<temporal.businesstemporal>> dnested::T { who: String[1]; car: String[1]; }
Class dnested::N { who: String[1]; car: String[1]; }
Class dnested::L { who: String[1]; cars: String[*]; }
Class dnested::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dnested::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dnested::TO { who: String[1]; vehicle: dnested::TV[1]; }
###Mapping
Mapping dnested::M (
*dnested::TO: Pure { ~src dnested::O who: $src.name, vehicle: $src.vehicleAllVersions }
*dnested::TV: Pure { ~src dnested::V name: $src.name }
)
###Connection
JsonModelConnection dnested::J { class: dnested::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dnested::RT { mappings: [dnested::M]; connections: [ ModelStore: [ j: dnested::J ] ]; }
@@q Mnested nested dnested::RT
dnested::TO.all(%2020-10-15)->graphFetch(#{dnested::TO{who, vehicle(%2020-10-15){name}}}#)->serialize(#{dnested::TO{who, vehicle(%2020-10-15){name}}}#)
@@model Mnestedother
###Pure
Class <<temporal.businesstemporal>> dnestedother::V { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedother::O { name: String[1]; vehicle: dnestedother::V[1]; }
Class <<temporal.businesstemporal>> dnestedother::T { who: String[1]; car: String[1]; }
Class dnestedother::N { who: String[1]; car: String[1]; }
Class dnestedother::L { who: String[1]; cars: String[*]; }
Class dnestedother::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dnestedother::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedother::TO { who: String[1]; vehicle: dnestedother::TV[1]; }
###Mapping
Mapping dnestedother::M (
*dnestedother::TO: Pure { ~src dnestedother::O who: $src.name, vehicle: $src.vehicleAllVersions }
*dnestedother::TV: Pure { ~src dnestedother::V name: $src.name }
)
###Connection
JsonModelConnection dnestedother::J { class: dnestedother::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dnestedother::RT { mappings: [dnestedother::M]; connections: [ ModelStore: [ j: dnestedother::J ] ]; }
@@q Mnestedother nestedother dnestedother::RT
dnestedother::TO.all(%2020-10-15)->graphFetch(#{dnestedother::TO{who, vehicle(%2020-10-14){name}}}#)->serialize(#{dnestedother::TO{who, vehicle(%2020-10-14){name}}}#)
@@model Mnestedat
###Pure
Class <<temporal.businesstemporal>> dnestedat::V { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedat::O { name: String[1]; vehicle: dnestedat::V[1]; }
Class <<temporal.businesstemporal>> dnestedat::T { who: String[1]; car: String[1]; }
Class dnestedat::N { who: String[1]; car: String[1]; }
Class dnestedat::L { who: String[1]; cars: String[*]; }
Class dnestedat::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dnestedat::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedat::TO { who: String[1]; vehicle: dnestedat::TV[1]; }
###Mapping
Mapping dnestedat::M (
*dnestedat::TO: Pure { ~src dnestedat::O who: $src.name, vehicle: $src.vehicle(%2020-10-15) }
*dnestedat::TV: Pure { ~src dnestedat::V name: $src.name }
)
###Connection
JsonModelConnection dnestedat::J { class: dnestedat::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dnestedat::RT { mappings: [dnestedat::M]; connections: [ ModelStore: [ j: dnestedat::J ] ]; }
@@q Mnestedat nestedat dnestedat::RT
dnestedat::TO.all(%2020-10-15)->graphFetch(#{dnestedat::TO{who, vehicle(%2020-10-15){name}}}#)->serialize(#{dnestedat::TO{who, vehicle(%2020-10-15){name}}}#)
@@model Mnestedatother
###Pure
Class <<temporal.businesstemporal>> dnestedatother::V { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedatother::O { name: String[1]; vehicle: dnestedatother::V[1]; }
Class <<temporal.businesstemporal>> dnestedatother::T { who: String[1]; car: String[1]; }
Class dnestedatother::N { who: String[1]; car: String[1]; }
Class dnestedatother::L { who: String[1]; cars: String[*]; }
Class dnestedatother::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dnestedatother::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedatother::TO { who: String[1]; vehicle: dnestedatother::TV[1]; }
###Mapping
Mapping dnestedatother::M (
*dnestedatother::TO: Pure { ~src dnestedatother::O who: $src.name, vehicle: $src.vehicle(%2020-10-15) }
*dnestedatother::TV: Pure { ~src dnestedatother::V name: $src.name }
)
###Connection
JsonModelConnection dnestedatother::J { class: dnestedatother::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dnestedatother::RT { mappings: [dnestedatother::M]; connections: [ ModelStore: [ j: dnestedatother::J ] ]; }
@@q Mnestedatother nestedatother dnestedatother::RT
dnestedatother::TO.all(%2020-10-15)->graphFetch(#{dnestedatother::TO{who, vehicle(%2020-10-14){name}}}#)->serialize(#{dnestedatother::TO{who, vehicle(%2020-10-14){name}}}#)
@@model Mnestedversions
###Pure
Class <<temporal.businesstemporal>> dnestedversions::V { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedversions::O { name: String[1]; vehicle: dnestedversions::V[1]; }
Class <<temporal.businesstemporal>> dnestedversions::T { who: String[1]; car: String[1]; }
Class dnestedversions::N { who: String[1]; car: String[1]; }
Class dnestedversions::L { who: String[1]; cars: String[*]; }
Class dnestedversions::D { who: String[1]; on: Date[1]; }
Class <<temporal.businesstemporal>> dnestedversions::TV { name: String[1]; }
Class <<temporal.businesstemporal>> dnestedversions::TO { who: String[1]; vehicle: dnestedversions::TV[1]; }
###Mapping
Mapping dnestedversions::M (
*dnestedversions::TO: Pure { ~src dnestedversions::O who: $src.name, vehicle: $src.vehicleAllVersions }
*dnestedversions::TV: Pure { ~src dnestedversions::V name: $src.name }
)
###Connection
JsonModelConnection dnestedversions::J { class: dnestedversions::O; url: 'data:application/json,[{"businessDate":"2020-10-15","name":"Ram","vehicleAllVersions":[{"name":"A","businessDate":"2020-10-14"},{"name":"B","businessDate":"2020-10-15"}]}]'; }
###Runtime
Runtime dnestedversions::RT { mappings: [dnestedversions::M]; connections: [ ModelStore: [ j: dnestedversions::J ] ]; }
@@q Mnestedversions nestedversions dnestedversions::RT
dnestedversions::TO.all(%2020-10-15)->graphFetch(#{dnestedversions::TO{who, vehicleAllVersions{name}}}#)->serialize(#{dnestedversions::TO{who, vehicleAllVersions{name}}}#)
