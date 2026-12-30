// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.Compiler;
import com.legend.TypedQuery;
import com.legend.base.Nullable;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.AccessPointReads;
import com.legend.compiler.spec.AccessPointReads.Deployed;
import com.legend.compiler.spec.DatedReads;
import com.legend.compiler.spec.LandedViews;
import com.legend.compiler.spec.OrderView;
import com.legend.compiler.spec.typed.TypedAccessPointRead;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.database.Databases;
import com.legend.error.ErrorKind;
import com.legend.error.LakehouseFeature;
import com.legend.error.LegendCompileException;
import com.legend.error.MappingResolutionException;
import com.legend.error.NotImplementedException;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.Operand;
import com.legend.lowering.EqSame;
import com.legend.lowering.KeptOrder;
import com.legend.model.ConnectionDefinition;
import com.legend.model.DataProductDefinition;
import com.legend.model.DeploymentDefinition;
import com.legend.planner.HistoryPlanner.InSteps;
import com.legend.protocol.Protocol;
import com.legend.protocol.spec.DataProductAccessor;
import com.legend.protocol.spec.Variable;
import com.legend.sql.DialectCapability;
import com.legend.sql.OutputCol;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.dialect.BatchLanding;
import com.legend.sql.dialect.DeployedViews;
import com.legend.sql.dialect.RaiseSite;
import com.legend.sql.dialect.RenderedStatement;
import com.legend.sql.dialect.SqlDialect;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * THE PLAN THAT DEPLOYS A DEPLOYMENT on its history target: first the tables that its loads and refreshes land in ({@link
 * DeployedTables}), then its access points, each as a view, or as a function where it takes parameters
 * (docs/designs/2026-12-23-access-points-as-views.md): every access point of every data product the deployment deploys, in
 * a schema named for its product. A view's text is the statement that computes the access point on the deployment's own
 * tables. A read of the access point ({@code #P{product.accessPoint}#}) on the deployment is then a read of the view
 * ({@link #asDeployed}): a reader needs a right on it alone. The plan answers a row
 * for each access point, for each view or function of an earlier deploy that the model no longer makes, and for each table
 * in its schemas that none of its ingests has. SQL and data only: {@code exec.ProductRun#run} signs in and sends it.
 */
public final class AccessPointPlanner {

    private AccessPointPlanner() {
    }

    /** The plan that deploys {@code deployment}. Refused by name where it has no history target, or where one of its access
     *  points cannot be a view on a database that lite deploys views on; on any other each is left out, and said to be. */
    public static ExecutionPlan deploy(ModelContext ctx, String deployment) {
        try (var planning = com.legend.base.RunScope.plans("a deploy")) {
            return planned(ctx, deployment);
        }
    }

    /** {@code read} as it is deployed: its view, or its function called with the read's values. A product that {@code
     *  deployment} does not deploy is another team's, read as the deployment that does deploys it on the same database. Null
     *  where it is worked out from the tables behind it: on a runtime that is no deployment, or that has live tables; on a
     *  database with no such views; and {@code deployment}'s own, in what it lands and makes. Whether it was deployed only
     *  the database knows, which refuses one that was not. */
    static @Nullable TypedSpec asDeployed(ModelContext ctx, TypedAccessPointRead read, String deployment) {
        Protocol.PDeployment on = ctx.findDeployment(deployment).map(DeploymentDefinition::deployment).orElse(null);
        if (on == null || on.live() != null || on.history() == null) {
            return null;
        }
        boolean own = on.deploys().contains(read.product());
        SqlDialect dialect = Databases.dialect(ctx.findConnection(on.history().connection()).orElseThrow().databaseType());
        if (own && ctx.isOnHistoryOf(deployment) || dialect.deployedViews() == null) {
            return null;
        }
        String by = own ? deployment : DeploymentPlanner.deployerOf(ctx, read.product(), deployment);
        if (by == null) {
            throw new MappingResolutionException("the query reads the data product " + read.product() + ", which no deployment"
                    + " of this model deploys on the database of " + deployment + ": a product is read as it is deployed, so put"
                    + " it in the deploys of a deployment there, and deploy that", deployment);
        }
        String path = read.product() + "." + read.accessPoint();
        Known.Its deployed = worked(ctx, by, path, deployment);
        return AccessPointReads.asDeployed(read, by, deployed.as());
    }

    /** What each access point read so far is deployed as, by its deployment and its path. */
    private static final class Known {
        private final Map<String, Its> deployed = new java.util.concurrent.ConcurrentHashMap<>();

        private record Its(Deployed as, Asks asks) {
        }
    }

    /** What the text of an access point as deployed asks its database for {@code afresh}, or null, and what it {@code reads}
     *  of other teams: all that anyone who keeps its rows is told of its logic. */
    record Asks(LandedViews.@Nullable Afresh afresh, List<OthersRead> reads) {
    }

    /** What {@code accessPoint}, by its path, asks as {@code deployment} deploys it. */
    static Asks asks(ModelContext ctx, String accessPoint, String deployment) {
        return worked(ctx, deployment, accessPoint, deployment).asks();
    }

    /** {@code accessPoint}, by its path, as {@code by} deploys it, worked out once a model. Each is planned by itself: one met
     *  again on its own way there is refused, as read on {@code deployment}. */
    private static Known.Its worked(ModelContext ctx, String by, String accessPoint, String deployment) {
        Map<String, Known.Its> known = ctx.derived(Known.class, c -> new Known()).deployed;
        Known.Its its = known.get(by + " " + accessPoint);
        if (its == null) {
            List<String> way = ctx.workingOut();
            if (way.contains(accessPoint)) {
                List<String> round = new ArrayList<>(way.subList(way.indexOf(accessPoint), way.size()));
                round.add(accessPoint);
                throw new MappingResolutionException(AccessPointReads.itself("access point", accessPoint, round), deployment);
            }
            int at = accessPoint.lastIndexOf('.');
            its = deployed(ctx.workingOut(accessPoint), by, Databases.dialect(ctx.findConnection(java.util.Objects.requireNonNull(
                    ctx.findDeployment(by).orElseThrow().deployment().history()).connection()).orElseThrow().databaseType()),
                    accessPoint.substring(0, at), accessPoint.substring(at + 1));
            known.put(by + " " + accessPoint, its);
        }
        return its;
    }

    private static Known.Its deployed(ModelContext ctx, String deployment, SqlDialect dialect, String product,
            String accessPoint) {
        String path = product + "." + accessPoint;
        // another team's deployment is held to nothing here: its own deploy was
        ConnectionDefinition connection = ctx.findConnection(java.util.Objects.requireNonNull(ctx.findDeployment(deployment)
                .orElseThrow().deployment().history()).connection()).orElseThrow();
        Names names = new Names(java.util.Objects.requireNonNull(dialect.batchLanding()).longestName(),
                connection.databaseType().name());
        Protocol.PLakehouseAccessPoint point = ctx.findDataProduct(product).orElseThrow().dataProduct()
                .accessPointGroups().stream().flatMap(g -> g.accessPoints().stream()).filter(ap -> ap.id().equals(
                        accessPoint)).findFirst().orElseThrow();
        ModelContext onHistory = ctx.onHistoryOf(deployment);
        Point its = Point.of(product, point);
        String schema = names.schema(product);
        List<List<TypedSpec>> onItsTables = new ArrayList<>();
        SqlDdl.Kept text = written("the access point " + path, names.database, () -> text(onHistory, deployment, dialect, names,
                its, schema, onItsTables::add));
        SecondForm second = secondForm(onHistory, deployment, dialect, names, its, schema, onItsTables.getFirst());
        SqlDdl.CreateFunction asOf = second.text();
        List<TypedSpec> rows = onItsTables.getFirst();
        TypedQuery asked = read(onHistory, its);
        boolean asksItsReader = !DeployedViews.askingTheirReader(List.of(new DeployedViews.Made(path, text))).isEmpty();
        return new Known.Its(new Deployed(text.schema(), text.name(), asksItsReader, DatedReads.asKnownNow(onHistory, rows),
                DatedReads.periods(onHistory, rows), DatedReads.days(onHistory, rows), DatedReads.asksOneDay(rows), taken(text),
                columns(text), asOf == null ? AccessPointReads.noSecondForm(java.util.Objects.requireNonNull(second.none()))
                        : AccessPointReads.secondForm(asOf.name(), taken(asOf), columns(asOf)), order(asked, text.body()).shown()), new Asks(
                        HistoryPlanner.asks(text.body()), OthersRead.of(onHistory, text.body())));
    }

    /** The types of the parameters {@code text} takes: none where it is a view's. */
    private static List<SqlType> taken(SqlDdl.Kept text) {
        return text instanceof SqlDdl.CreateFunction f ? f.parameters().stream().map(SqlDdl.Parameter::type).toList() : List.of();
    }

    /** The columns {@code text} answers, as whoever reads it finds them. */
    private static List<OutputCol> columns(SqlDdl.Kept text) {
        List<String> named = text.answers();
        List<OutputCol> outputs = text.body().outputs();
        List<OutputCol> columns = new ArrayList<>();
        for (int i = 0; i < named.size(); i++) {
            columns.add(new OutputCol(named.get(i), outputs.get(i).type(), outputs.get(i).nullable(),
                    OutputCol.Origin.PHYSICAL));
        }
        return columns;
    }

    /** The dates by which an access point is asked for its rows as they stood at a time, after its own parameters, or why it
     *  is not asked so. */
    private record Dates(List<String> names, @Nullable String none) {
        static Dates none(String why) {
            return new Dates(List.of(), why);
        }
    }

    /** By which dates {@code point} may be asked for its past, {@code onItsTables} its query once it stands on the tables it
     *  reads. By none where the query asks what no time answers, or where its second form's name ({@link
     *  DataProductAccessor#AS_OF}) or a parameter's is taken. What a page offers ({@link #dates}), and what a deploy writes
     *  ({@link #secondForm}), are both as this answers; it writes nothing itself, since a page asks it of every access point. */
    private static Dates dates(ModelContext ctx, String deployment, SqlDialect dialect, Names names, Point point,
            List<TypedSpec> onItsTables) {
        String asks = DatedReads.asksBeside(onItsTables);
        if (asks != null) {
            return Dates.none(asks);
        }
        DataProductDefinition product = ctx.findDataProduct(point.product()).orElseThrow();
        List<Protocol.PLakehouseAccessPoint> its = product.dataProduct().accessPointGroups().stream().flatMap(g ->
                g.accessPoints().stream()).toList();
        // whoever is given that team's rows need not be given their past, and is not to be kept from a deploy by it
        Set<String> theirs = DataProducts.whole(ctx, deployment, product, its.stream().filter(ap -> ap.id().equals(point.id()))
                .findFirst().orElseThrow()).products();
        if (!theirs.isEmpty()) {
            return Dates.none("it reads " + String.join(" and ", theirs) + " of another team, whose past is"
                    + " that team's to give: ask it of that product");
        }
        if (!java.util.Objects.requireNonNull(dialect.batchLanding()).readsAtADate()) {
            return Dates.none("a dataset is not read at a past time on " + names.database + " yet");
        }
        List<String> dates = DatedReads.asksOneDay(onItsTables) ? List.of(DataProductAccessor.KNOWN_AT,
                DataProductAccessor.TRUE_ON) : List.of(DataProductAccessor.KNOWN_AT);
        for (Variable own : point.parameters()) {
            if (dates.stream().anyMatch(own.name()::equalsIgnoreCase)) {
                return Dates.none("it has a parameter of its own named " + own.name());
            }
        }
        String name = point.id() + DataProductAccessor.AS_OF;
        if (its.stream().anyMatch(ap -> ap.id().equalsIgnoreCase(name))) {
            return Dates.none("the data product has an access point of its own named " + name);
        }
        if (names.isLonger(name)) {
            return Dates.none("its name, " + name + ", would be longer than " + names.database + " keeps (" + names.longest
                    + " bytes)");
        }
        return new Dates(dates, null);
    }

    /** An access point's second form, its rows as they stood at a time, as the function it is deployed as; or why there is
     *  none. */
    private record SecondForm(SqlDdl.@Nullable CreateFunction text, @Nullable String none) {
    }

    /** The second form of {@code point}, {@code onItsTables} its query once it stands on the tables it reads: the same query,
     *  asked by its second form's name. None where it is asked by no {@link #dates}, or where the database's text of it is
     *  refused; that is said, and the first is deployed. */
    private static SecondForm secondForm(ModelContext ctx, String deployment, SqlDialect dialect, Names names, Point point,
            String schema, List<TypedSpec> onItsTables) {
        Dates asked = dates(ctx, deployment, dialect, names, point, onItsTables);
        if (asked.none() != null) {
            return new SecondForm(null, asked.none());
        }
        List<Variable> dates = asked.names().stream().map(DataProductAccessor::date).toList();
        List<Variable> parameters = new ArrayList<>(point.parameters());
        parameters.addAll(dates);
        String when = "As known at " + DataProductAccessor.KNOWN_AT + ", in UTC, a day alone being its first moment"
                + (dates.size() == 1 ? "" : ", and as held on " + DataProductAccessor.TRUE_ON);
        String says = point.description() == null || point.description().strip().isEmpty() ? when + "." : when + ": "
                + point.description().strip();
        Point second = new Point(point.product(), point.id() + DataProductAccessor.AS_OF, parameters, says);
        try {
            return new SecondForm((SqlDdl.CreateFunction) text(ctx, deployment, dialect, names, second, schema, body -> {
            }), null);
        } catch (DialectCapability | NotImplementedException | LegendCompileException | IllegalArgumentException refused) {
            return new SecondForm(null, String.valueOf(refused.getMessage()));
        }
    }

    /** The names of the dates that {@code point} of {@code product} may be asked as of on {@code deployment}, which reads it as
     *  another deploys it or deploys it itself:
     *  none where it is asked by none, nor where the access point itself is refused. */
    static List<String> dates(ModelContext ctx, String deployment, String product, Protocol.PLakehouseAccessPoint point) {
        String deployer = DeploymentPlanner.deployerOf(ctx, product, deployment);
        if (deployer == null) {
            return List.of();
        }
        ConnectionDefinition.DatabaseType database = ctx.findConnection(java.util.Objects.requireNonNull(ctx.findDeployment(
                deployer).orElseThrow().deployment().history()).connection()).orElseThrow().databaseType();
        List<TypedSpec> onItsTables = DataProducts.onItsTables(ctx, product, point);
        if (onItsTables.isEmpty()) {
            return List.of();
        }
        SqlDialect dialect = Databases.dialect(database);
        Names names = new Names(java.util.Objects.requireNonNull(dialect.batchLanding()).longestName(), database.name());
        return dates(ctx, deployer, dialect, names, Point.of(product, point), onItsTables).names();
    }

    /** What is deployed of an access point: its name in its product, its parameters, and what it says of itself. */
    private record Point(String product, String id, List<Variable> parameters, @Nullable String description) {
        static Point of(String product, Protocol.PLakehouseAccessPoint point) {
            return new Point(product, point.id(), point.func().parameters(), point.description());
        }

        String path() {
            return product + "." + id;
        }
    }

    private static ExecutionPlan planned(ModelContext ctx, String deployment) {
        ConnectionDefinition connection = DeploymentPlanner.history(ctx, deployment);
        SqlDialect dialect = Databases.dialect(connection.databaseType());
        DeployedViews views = dialect.deployedViews();
        BatchLanding landing = java.util.Objects.requireNonNull(dialect.batchLanding());
        // the deployment's own tables are read where their history is, whatever live target it has beside it
        ModelContext onHistory = ctx.onHistoryOf(deployment);
        Names names = new Names(landing.longestName(), connection.databaseType().name());
        List<DeployedViews.Made> made = new ArrayList<>();
        Map<String, String> noPast = new LinkedHashMap<>();
        List<DeployedViews.Unmade> unmade = new ArrayList<>();
        List<String> schemas = new ArrayList<>();
        for (String name : new LinkedHashSet<>(ctx.findDeployment(deployment).orElseThrow().deployment().deploys())) {
            DataProductDefinition product = ctx.findDataProduct(name).orElse(null);
            if (product == null) {
                continue;
            }
            String schema = names.schema(name);
            schemas.add(schema);
            for (Protocol.PAccessPointGroup group : product.dataProduct().accessPointGroups()) {
                for (Protocol.PLakehouseAccessPoint point : group.accessPoints()) {
                    String path = name + "." + point.id();
                    String served = point.targetEnvironment();
                    if (served != null && !served.equals(connection.databaseType().name())) {
                        unmade.add(new DeployedViews.Unmade(path, null, "its target is " + served));
                        continue;
                    }
                    if (views == null) {
                        unmade.add(new DeployedViews.Unmade(path, null, "access points are not deployed as views on "
                                + names.database + " so far"));
                        continue;
                    }
                    Point first = Point.of(name, point);
                    List<List<TypedSpec>> onItsTables = new ArrayList<>();
                    DeployedViews.Made now = new DeployedViews.Made(path, written("the access point " + path, names.database, () ->
                            text(onHistory, deployment, dialect, names, first, schema, onItsTables::add)));
                    made.add(now);
                    SecondForm second = secondForm(onHistory, deployment, dialect, names, first, schema,
                            onItsTables.getFirst());
                    if (second.text() != null) {
                        made.add(new DeployedViews.Made(path + DataProductAccessor.AS_OF, second.text(), now));
                    } else {
                        noPast.put(path, java.util.Objects.requireNonNull(second.none()));
                    }
                }
            }
            if (views != null) {
                List<DeployedViews.Made> its = made.stream().filter(m -> m.text().schema().equals(schema)
                        && m.now() == null).toList();
                if (!its.isEmpty()) {
                    Map<String, String> none = new LinkedHashMap<>();
                    for (DeployedViews.Made point : its) {
                        String id = point.path().substring(name.length() + 1);
                        String why = noState(product, id, names);
                        if (why != null) {
                            none.put(id, why);
                            unmade.add(new DeployedViews.Unmade(point.path() + RefreshedView.STATE, null, why + ", so no other"
                                    + " team keeps or shares what it works out over " + point.path()));
                        }
                    }
                    for (DeployedViews.Made record : RefreshedView.of(onHistory, deployment, dialect, product, schema, its,
                            new Names(names.longest, names.database)::schema, none)) {
                        made.add(record);
                        if (record.told()) {
                            noPast.put(record.path(), "it says how the access points stand now");
                        }
                    }
                }
            }
        }
        ExecutionPlan.Target target = Targets.of(new ExecutionPlan.Database.Declared(ConnectionPlans.ofHistory(ctx, deployment),
                null), dialect);
        DeployedTables tables = new DeployedTables(ctx, deployment, dialect, target);
        unmade.addAll(tables.leftOut());
        // what is committed a statement at a time, and what is sent in the one transaction after
        List<ExecutionPlan.Node> alone = new ArrayList<>();
        List<ExecutionPlan.Node> steps = new ArrayList<>();
        List<ExecutionPlan.Node> asking = tables.alone() ? alone : steps;
        String whole = "the deployment " + deployment;
        Asked asked = new Asked(whole, names.database, dialect, target);
        if (views == null) {
            asking.addAll(tables.asked());
            asking.addAll(tables.made());
            steps.add(answering(PlanMaker.sql(leftOut(unmade), dialect, target)));
            return planned(alone, steps);
        }
        Stream.concat(Stream.concat(made.stream().map(its -> its.text().body()).flatMap(text -> OthersRead.tried(text).stream()),
                HistoryPlanner.readsOfOthers(ctx, deployment).stream()).collect(Collectors.toCollection(LinkedHashSet::new)).stream(), others(ctx, deployment, names).entrySet().stream()
                        .flatMap(its -> Stream.concat(Stream.of(its.getKey().asked()), its.getValue().stream().map(its.getKey()
                                ::closes)))).forEach(q -> asking.add(new ExecutionPlan.Check(PlanMaker.sql(q, dialect, target))));
        if (tables.undone()) {
            // what is deployed is asked once a second deploy has waited for the first
            steps.addAll(tables.made());
            steps.addAll(asked.checks(made, () -> views.asked(made)));
        } else {
            // nothing undoes what is made from here on, so everything is asked before that
            asking.addAll(asked.checks(made, () -> views.asked(made)));
            asking.addAll(tables.asked());
            String tried = made.isEmpty() ? null : written(whole, names.database, () -> views.tried(made, tables.willBe()));
            if (tried != null) {
                asking.add(PlanMaker.script("the access points tried", tried, dialect, target));
            }
            asking.addAll(asked.checks(made, () -> views.typesAsked(made, tables.willBe())));
        }
        if (tables.alone()) {
            alone.addAll(tables.made());
        }
        for (String schema : DeployedViews.schemas(made)) {
            steps.add(sent("a schema's making", landing.whereMissing(new SqlDdl.CreateSchema(schema, false)), target));
        }
        List<DeployedViews.Made> askingTheirReader = DeployedViews.askingTheirReader(made);
        steps.addAll(asked.checks(askingTheirReader, () -> views.readerTold(askingTheirReader)));
        if (!tables.undone() && !tables.alone()) {
            steps.addAll(tables.made());
        }
        for (DeployedViews.Made its : made) {
            steps.addAll(asked.sent("the access point " + its.path(), () -> views.making(its)));
        }
        if (tables.undone()) {
            steps.addAll(asked.checks(made, () -> views.typesHeld(made)));
        }
        steps.add(answering(PlanMaker.sql(new RenderedStatement(written(whole, names.database, () -> views.answer(made, noPast,
                unmade, tables.behind(), schemas, tables.all())), List.of()), dialect, target)));
        return planned(alone, steps);
    }

    /** What {@code deployment}'s access points and its materialized views read of other teams, each with the access points that
     *  stand on it. */
    static Map<OthersRead, List<String>> others(ModelContext ctx, String deployment) {
        ConnectionDefinition.DatabaseType on = ctx.findConnection(java.util.Objects.requireNonNull(ctx.findDeployment(deployment)
                .orElseThrow().deployment().history()).connection()).orElseThrow().databaseType();
        return others(ctx, deployment, new Names(java.util.Objects.requireNonNull(Databases.dialect(on).batchLanding())
                .longestName(), on.name()));
    }

    /** Why no view says which state the access point {@code id} of {@code product} is in, as a deploy makes one of its name and
     *  {@link RefreshedView#STATE} beside each; null where one does. */
    private static @Nullable String noState(DataProductDefinition product, String id, Names names) {
        String name = id + RefreshedView.STATE;
        return product.dataProduct().accessPointGroups().stream().flatMap(g -> g.accessPoints().stream()).anyMatch(ap -> ap.id()
                .equalsIgnoreCase(name)) ? "the data product has an access point of its own named " + name : names.isLonger(name)
                        ? "its name, " + name + ", would be longer than " + names.database + " keeps (" + names.longest + " bytes)"
                        : null;
    }

    private static Map<OthersRead, List<String>> others(ModelContext ctx, String deployment, Names names) {
        Map<String, List<String>> readers = new java.util.LinkedHashMap<>();
        for (String name : ctx.findDeployment(deployment).orElseThrow().deployment().deploys()) {
            ctx.findDataProduct(name).ifPresent(product -> product.dataProduct().accessPointGroups().stream().flatMap(g ->
                    g.accessPoints().stream()).forEach(ap -> {
                        DataProducts.Read read = DataProducts.whole(ctx, deployment, product, ap);
                        Stream.concat(read.products().stream(), RefreshedView.views(ctx, deployment, read).stream().flatMap(v ->
                                DataProducts.whole(ctx, deployment, v).products().stream())).collect(Collectors.toCollection(
                                        LinkedHashSet::new)).forEach(other ->
                                        readers.computeIfAbsent(other, o -> new ArrayList<>()).add(name + "." + ap.id()));
                    }));
        }
        DeploymentPlanner.landed(ctx, deployment).views().forEach(v -> DataProducts.whole(ctx, deployment, ctx.findIngestView(
                v.ingest(), v.name()).orElseThrow()).products().forEach(other -> readers.computeIfAbsent(other, o ->
                        new ArrayList<>())));
        Map<OthersRead, List<String>> all = new java.util.LinkedHashMap<>();
        readers.forEach((path, by) -> {
            String product = path.substring(0, path.lastIndexOf('.'));
            String none = noState(ctx.findDataProduct(product).orElseThrow(), path.substring(product.length() + 1), names);
            if (none != null) {
                throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS, "what is worked out over " + path + " of another"
                        + " team is not kept or shared, for nothing there says which state that is in: " + none + ". Its team can"
                        + " give it another name");
            }
            all.put(new OthersRead(path, java.util.Objects.requireNonNull(DeploymentPlanner.deployerOf(ctx, product, deployment)),
                    new Names(names.longest, names.database).schema(product)), by);
        });
        return all;
    }

    /** A plan of {@code alone}, each committed by itself, then {@code steps} in one transaction. */
    private static ExecutionPlan planned(List<ExecutionPlan.Node> alone, List<ExecutionPlan.Node> steps) {
        return ExecutionPlan.writing(List.of(), new ExecutionPlan.Sequence(alone.stream().map(n -> n instanceof ExecutionPlan.Check c
                ? new ExecutionPlan.Effect(c.sql()) : (ExecutionPlan.Effect) n).toList(), steps, List.of()));
    }

    /** How the statements that a database's own views and functions take are the plan's. */
    private record Asked(String whole, String database, SqlDialect dialect, ExecutionPlan.Target target) {

        /** What {@code statements} writes for {@code made}, each sent for what it does; none where that is empty. */
        List<ExecutionPlan.Effect> sent(List<DeployedViews.Made> made, Supplier<List<RenderedStatement>> statements) {
            return made.isEmpty() ? List.of() : sent(whole, statements);
        }

        List<ExecutionPlan.Effect> sent(String what, Supplier<List<RenderedStatement>> statements) {
            return written(what, database, statements).stream().map(s -> new ExecutionPlan.Effect(PlanMaker.sql(s, dialect,
                    target), null)).toList();
        }

        /** As {@link #sent}, each that may raise a query for its raise. */
        List<ExecutionPlan.Node> checks(List<DeployedViews.Made> made, Supplier<List<RenderedStatement>> statements) {
            return sent(made, statements).stream().<ExecutionPlan.Node>map(e -> e.sql().sites().isEmpty() ? e
                    : new ExecutionPlan.Check(e.sql())).toList();
        }
    }

    private static ExecutionPlan.Node answering(ExecutionPlan.Sql answer) {
        return new ExecutionPlan.TdsResult(ExecutionPlan.TdsResult.Shape.RELATION, DeployedViews.ANSWER.stream().map(c ->
                new ExecutionPlan.Column(c, "String", new ExecutionPlan.Multiplicity(0, 1), "VARCHAR", null, null, null))
                .toList(), answer);
    }

    /** The answer where nothing but tables is deployed: a row for each of {@code unmade}, in their order. */
    private static SqlQuery leftOut(List<DeployedViews.Unmade> unmade) {
        List<SqlQuery> rows = new ArrayList<>();
        for (DeployedViews.Unmade u : unmade) {
            rows.add(leftOut(rows.size(), u, null));
        }
        if (rows.isEmpty()) {
            rows.add(leftOut(0, new DeployedViews.Unmade("", null, ""), new SqlExpr.BoolLit(false)));
        }
        SqlSource all = new SqlSource.Subselect(rows.size() == 1 ? rows.getFirst() : SqlUnion.ofBranches(rows, true), "r",
                null);
        return InSteps.select(all, null, DeployedViews.ANSWER.stream().map(c -> InSteps.value(c, SqlType.Scalar.VARCHAR,
                InSteps.inner("r", c))).toList()).withOrderBy(List.of(SqlSelect.SortKey.asc(InSteps.inner("r", "ord"))));
    }

    private static SqlQuery leftOut(int order, DeployedViews.Unmade u, @Nullable SqlExpr where) {
        List<String> answer = DeployedViews.ANSWER;
        return InSteps.select(new SqlSource.Dual(), where, List.of(InSteps.value("ord", SqlType.Scalar.BIGINT,
                new SqlExpr.IntLit(order)), said(answer.get(0), u.path()), said(answer.get(1), u.name()),
                said(answer.get(2), u.kind()), said(answer.get(3), null)));
    }

    private static SqlSelect.Projection said(String column, @Nullable String text) {
        SqlType type = SqlType.Scalar.VARCHAR;
        return InSteps.value(column, type, text == null ? new SqlExpr.NullLit() : new SqlExpr.StringLit(text));
    }

    /** What {@code work} writes. What its dialect cannot write in a text any session reads is refused in the dialect's
     *  words, naming {@code what}. */
    private static <T> T written(String what, String database, Supplier<T> work) {
        try {
            return work.get();
        } catch (DialectCapability refused) {
            throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS,
                    what + " is not deployed on " + database + ": " + refused.getMessage());
        }
    }

    private static ExecutionPlan.Node sent(String what, String statement, ExecutionPlan.Target target) {
        return new ExecutionPlan.Effect(PlanMaker.text(what, statement, target), null);
    }

    /** The order of the rows that {@code read} asks for, of {@code body}, the statement it is deployed as. */
    private static KeptOrder order(TypedQuery read, SqlQuery body) {
        List<TypedSpec> function = PlanMaker.inlined(read);
        return KeptOrder.of(body, OrderView.of(function.getLast(), function) == OrderView.SORTED);
    }

    private static TypedQuery read(ModelContext ctx, Point point) {
        return Compiler.queryResolved(ctx, DataProductAccessor.withItsOwnParameters(point.product(), point.id(),
                point.parameters()));
    }

    /** {@code point} as the view or the function it is deployed as: its body the statement lite's own read of it plans on
     *  the deployment, its columns that read's. {@code onItsTables} is handed its query once it stands on what it reads. */
    private static SqlDdl.Kept text(ModelContext ctx, String deployment, SqlDialect dialect, Names names, Point point,
            String schema, java.util.function.Consumer<List<TypedSpec>> onItsTables) {
        String path = point.path();
        TypedQuery read = read(ctx, point);
        AccessPointReads.deployed(read.specs(), path, deployment, read.body().getLast());
        if (!AccessPointReads.tellsColumns(read.specs(), read.body().getLast())) {
            throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS, "the access point " + path
                    + " is not deployed on " + names.database + ": it does more with the rows of a function that says of them only"
                    + " Relation<Any>, and lite does not tell their columns there so far. Have that function say them, as in"
                    + " Relation<(ID: Integer[1])>[1]");
        }
        PlanMaker.Read planned = PlanMaker.readOfAFunction(read, deployment, onItsTables);
        SqlQuery body = asTheirParametersTake(ctx, planned.statement(), read.parameters());
        if (body == null || !(planned.plan().root() instanceof ExecutionPlan.TdsResult rows)) {
            throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS,
                    "the access point " + path + " is not read by one statement on "
                    + names.database + ", so it is not deployed as a view so far");
        }
        DeployedViews views = dialect.deployedViews();
        KeptOrder order = order(read, body);
        if (views != null && order.hidden() != null) {
            throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS, "the access point " + path
                    + " is not deployed on " + names.database + ": it is sorted by " + order.hidden() + (order.lost()
                    ? " before its rows are made distinct or grouped" : ", which it does not show") + ", and a view keeps no"
                    + " order, so nobody could ask for its rows in that one. " + (order.lost() ? "Sort it after that by what it"
                    + " shows" : "Show it, sort after the select by what it shows") + ", or take the sort away");
        }
        List<OutputCol> outputs = body.outputs();
        if (outputs.size() != rows.columns().size()) {
            throw new IllegalStateException("the access point " + path + " answers " + rows.columns().size()
                    + " columns, and its statement " + outputs.size());
        }
        List<SqlDdl.Returned> columns = new ArrayList<>();
        for (int i = 0; i < outputs.size(); i++) {
            columns.add(new SqlDdl.Returned(rows.columns().get(i).name(), outputs.get(i).type()));
        }
        columns.forEach(c -> names.kept(c.name(), "a column of the access point " + path));
        List<SqlDdl.Parameter> parameters = read.parameters().stream().map(p -> new SqlDdl.Parameter(p.name(),
                argument(path, p), refusesNone(p))).toList();
        names.distinct("the access point " + path, "parameter", parameters.stream().map(SqlDdl.Parameter::name)
                .toList());
        List<SqlDdl.Worded> raises = new ArrayList<>(dialect.ofAFunction().renderStatement(body).sites().stream().map(site -> new SqlDdl.Worded(
                site.kind(), site.operands(), words(path, site))).toList());
        parameters.stream().filter(SqlDdl.Parameter::refusesNone).forEach(p -> raises.add(p.refusedIn(
                ErrorKind.PARAMETER_OF_TOO_FEW.sentence(List.of(p.name())))));
        String name = names.object(schema, point.id(), path);
        String comment = DeployedViews.comment(point.description(), path);
        return parameters.isEmpty()
                ? new SqlDdl.CreateView(schema, name, columns.stream().map(SqlDdl.Returned::name).toList(), comment, body,
                        raises)
                : new SqlDdl.CreateFunction(schema, name, parameters, columns, comment, body, raises);
    }

    /** {@code body} where each read of a parameter refuses what lite's own read refuses as it is given, and a function's
     *  reader can give all the same: for an enumeration's value, or a list of them, a text that is none of them, for a list
     *  of at least so many values one of fewer. */
    private static @Nullable SqlQuery asTheirParametersTake(ModelContext ctx, @Nullable SqlQuery body,
            List<QueryParameters.Declared> parameters) {
        Map<String, SqlExpr> checked = new LinkedHashMap<>();
        Map<String, List<SqlExpr.Case.When>> refused = new LinkedHashMap<>();
        for (QueryParameters.Declared p : parameters) {
            boolean many = p.multiplicity() instanceof Multiplicity.Bounded b && b.upper() == null;
            List<SqlExpr.Case.When> its = new ArrayList<>();
            if (p.type() instanceof Type.EnumType) {
                List<String> values = p.declaration(ctx).enumValues();
                SqlExpr other = refusal(RaiseKind.PARAMETER_NOT_OF_ENUMERATION, p.name(), p.pureType(), String.join(", ", values));
                if (many) {
                    List<SqlExpr> held = new ArrayList<>(List.of(p.slot()));
                    values.forEach(value -> held.add(new SqlExpr.StringLit(value)));
                    its.add(new SqlExpr.Case.When(new SqlExpr.Call(SqlFn.LIST_HOLDS_OTHER, held), other));
                } else {
                    SqlExpr isOne = values.stream().map(value -> EqSame.ofThePlansOwn(p.slot(), new SqlExpr.StringLit(value)))
                            .reduce((a, b) -> SqlExpr.Call.of(SqlFn.OR, a, b)).orElseThrow();
                    checked.put(p.name(), new SqlExpr.Case(List.of(new SqlExpr.Case.When(isOne, p.slot())), other,
                            SqlExpr.Reason.RAISE));
                }
            }
            if (many && p.multiplicity() instanceof Multiplicity.Bounded b && b.lower() > 0) {
                its.add(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.LESS, SqlExpr.Call.of(SqlFn.COALESCE, SqlExpr.Call.of(
                        SqlFn.LIST_LENGTH, p.slot()), new SqlExpr.IntLit(0)), new SqlExpr.IntLit(b.lower())),
                        refusal(RaiseKind.PARAMETER_OF_TOO_FEW, p.name(), Integer.toString(b.lower()))));
            }
            if (!its.isEmpty()) {
                refused.put(p.name(), its);
            }
        }
        return body == null || checked.isEmpty() && refused.isEmpty() ? body : new SqlRewriter() {
            @Override
            protected SqlExpr expr(SqlExpr e) {
                if (e instanceof SqlExpr.PlanParam p) {
                    return checked.getOrDefault(p.name(), e);
                }
                // a list is refused by what reads it, which takes it as it is
                return e.children().stream().map(c -> c instanceof SqlExpr.PlanParam p ? refused.get(p.name()) : null)
                        .filter(java.util.Objects::nonNull).findFirst()
                        .<SqlExpr>map(its -> new SqlExpr.Case(its, e, SqlExpr.Reason.RAISE)).orElse(e);
            }
        }.rewrite(body);
    }

    /** Whether no value given for {@code p} is refused, as lite's own read refuses it: where it takes one; an
     *  enumeration's is refused with every other text that is none of its values ({@link #asTheirParametersTake}). */
    private static boolean refusesNone(QueryParameters.Declared p) {
        return p.type() instanceof Type.Primitive && p.multiplicity() instanceof Multiplicity.Bounded b && b.lower() == 1
                && Integer.valueOf(1).equals(b.upper());
    }

    private static SqlExpr refusal(RaiseKind kind, String... facts) {
        return SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(kind, java.util.Arrays.stream(facts).<SqlExpr>map(
                SqlExpr.StringLit::new).toList()));
    }

    /** The type of a function's argument for the parameter {@code p}: one value or none, or a list, of a type every
     *  database lite deploys on takes as such an argument. */
    private static SqlType argument(String path, QueryParameters.Declared p) {
        boolean one = p.multiplicity() instanceof Multiplicity.Bounded b && Integer.valueOf(1).equals(b.upper());
        boolean many = p.multiplicity() instanceof Multiplicity.Bounded b && b.upper() == null;
        SqlType type = p.type() instanceof Type.EnumType && (one || many)
                ? one ? SqlType.Scalar.VARCHAR : new SqlType.Array(SqlType.Scalar.VARCHAR)
                : !(p.type() instanceof Type.Primitive primitive) || !one && !many ? null : one ? TAKEN.get(primitive)
                : LISTED.contains(primitive) ? new SqlType.Array(java.util.Objects.requireNonNull(TAKEN.get(primitive))) : null;
        if (type == null) {
            throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS,
                    "the access point " + path + " takes " + p.name() + ": " + p.pureType()
                    + p.multiplicity().text() + ", and a function's parameter is one value or none of a String,"
                    + " an Integer, a Float, a Decimal, a Number, a Boolean, a StrictDate, a DateTime, a Date or an enumeration, or a list of String,"
                    + " Integer, StrictDate or an enumeration");
        }
        return type;
    }

    private static final Map<Type.Primitive, SqlType> TAKEN = Map.of(Type.Primitive.STRING, SqlType.Scalar.VARCHAR,
            Type.Primitive.INTEGER, SqlType.Scalar.BIGINT, Type.Primitive.FLOAT, SqlType.Scalar.DOUBLE,
            Type.Primitive.DECIMAL, new SqlType.Decimal(38, 18), Type.Primitive.NUMBER, new SqlType.Decimal(38, 18),
            Type.Primitive.BOOLEAN, SqlType.Scalar.BOOLEAN, Type.Primitive.STRICT_DATE, SqlType.Scalar.DATE,
            Type.Primitive.DATE_TIME, SqlType.Scalar.TIMESTAMP, Type.Primitive.DATE, SqlType.Scalar.TIMESTAMP);

    private static final Set<Type.Primitive> LISTED = Set.of(Type.Primitive.STRING, Type.Primitive.INTEGER,
            Type.Primitive.STRICT_DATE);

    /** The words {@code site} raises with in a view's text, whose reader has no plan to read a site's number in: its
     *  kind's sentence over the words the program wrote. A value only a run's writer prints is refused by name. */
    private static String words(String path, RaiseSite site) {
        ErrorKind kind = ErrorKind.valueOf(site.kind().name());
        List<Operand> operands = site.operands().stream().map(Operand::of).toList();
        ErrorKind.Form form = kind.form(operands.size(), i -> operands.get(i) instanceof Operand.Text t
                && t.value().isEmpty());
        List<String> values = new ArrayList<>();
        for (int i = 0; i < operands.size(); i++) {
            Operand operand = operands.get(i);
            boolean asWritten = form.slot(i) == ErrorKind.Slot.TEXT;
            if (operand instanceof Operand.Computed) {
                values.add(ErrorKind.COMPUTED);
            } else if (asWritten && operand instanceof Operand.Text text) {
                values.add(text.value());
            } else if (asWritten && operand instanceof Operand.Int whole) {
                values.add(Long.toString(whole.value()));
            } else if (asWritten && operand instanceof Operand.Bool truth) {
                values.add(Boolean.toString(truth.value()));
            } else {
                throw new NotImplementedException(LakehouseFeature.VIEWS_AND_FUNCTIONS,
                        "the access point " + path + " can raise " + kind + " over a value"
                        + " written in its function, which a view's text does not say so far");
            }
        }
        return kind.sentence(values);
    }

    /** The names a deploy makes on one database: each within what the database keeps of a name, and no two the same to
     *  a database that reads a bare name in any case. */
    private static final class Names {
        private final int longest;
        private final String database;
        private final Map<String, String> schemas = new LinkedHashMap<>();
        private final Map<String, String> objects = new LinkedHashMap<>();

        Names(int longest, String database) {
            this.longest = longest;
            this.database = database;
        }

        /** The schema of {@code product}: its path, {@code __} for each {@code ::}. */
        String schema(String product) {
            String schema = kept(product.replace("::", "__"), "the data product " + product + "'s schema");
            String other = schemas.putIfAbsent(schema.toLowerCase(Locale.ROOT), product);
            if (other != null && !other.equals(product)) {
                throw new IllegalArgumentException("the data products " + other + " and " + product + " would be deployed"
                        + " in one schema, " + schema + ": a schema holds one product alone");
            }
            return schema;
        }

        /** The name of the access point {@code path}, {@code id}, in {@code schema}. */
        String object(String schema, String id, String path) {
            String other = objects.putIfAbsent((schema + "." + id).toLowerCase(Locale.ROOT), path);
            if (other != null) {
                throw new IllegalArgumentException("the access points " + other + " and " + path + " would be deployed"
                        + " under one name, " + schema + "." + id + ": a database reads a name in any case");
            }
            return kept(id, "the access point " + path + "'s name");
        }

        void distinct(String of, String what, List<String> names) {
            Map<String, String> seen = new LinkedHashMap<>();
            for (String name : names) {
                String other = seen.putIfAbsent(kept(name, "a " + what + " of " + of).toLowerCase(Locale.ROOT), name);
                if (other != null) {
                    throw new IllegalArgumentException(of + " has two " + what + "s that are one name to a database, " + other
                            + " and " + name);
                }
            }
        }

        boolean isLonger(String name) {
            return name.getBytes(StandardCharsets.UTF_8).length > longest;
        }

        private String kept(String name, String what) {
            if (isLonger(name)) {
                throw new IllegalArgumentException(what + ", " + name + ", is longer than " + database + " keeps of a name ("
                        + longest + " bytes)");
            }
            return name;
        }
    }
}
