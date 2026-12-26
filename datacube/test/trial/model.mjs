// THE TRIAL'S MODEL: one ingest whose history is on a database, its access points, and a data space over the same rows.
export const OPEN = 999999999;

/** `own`: the schema and the package; `connection(path, store)`: the database's connection as the model writes it. */
export const model = (own, connection) => `###Lakehouse
Ingest ${own}::Trades Delta<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup=${own}
[
  TRADE( ID: Varchar(20)[1], SYMBOL: Varchar(12)[1], DESK: Varchar(20), REGION: Varchar(10), TRADER: Varchar(20), TRADE_DATE: Date, BOOKED_AT: Timestamp,
    QTY: BigInt, PRICE: Decimal(18,6), NOTIONAL: Decimal(20,2), PNL: Double, HEDGED: Boolean ) pk=[ ID ];
]

Deployment ${own}::Kept { deploys: [ ${own}::Trades, ${own}::Desk ]; history: ${own}::On; }

###DataProduct
DataProduct ${own}::Desk
{
  title: 'Desk'
  accessPoints: [ tables ('Its tables') [
    current ('The trades as they are now'): LH(|#I{${own}::Trades.TRADE}#->latest()),
    of_desk ('One desk'): LH(desk: String[1]|#I{${own}::Trades.TRADE}#->latest()->filter(t|$t.DESK == $desk))
  ] ]
}

###Relational
Database ${own}::DB
(
  Schema ${own}
  (
    Table TRADE_NOW ( ID VARCHAR(20) PRIMARY KEY, SYMBOL VARCHAR(12), DESK VARCHAR(20), REGION VARCHAR(10), TRADER VARCHAR(20), TRADE_DATE DATE, BOOKED_AT TIMESTAMP,
      QTY BIGINT, PRICE DECIMAL(18,6), NOTIONAL DECIMAL(20,2), PNL DOUBLE, HEDGED BIT )
    Table DESK ( NAME VARCHAR(20) PRIMARY KEY, HEAD VARCHAR(20) )
  )
  Join TradeDesk( ${own}.TRADE_NOW.DESK = ${own}.DESK.NAME )
)

###Pure
Class ${own}::Trade { id: String[1]; symbol: String[1]; region: String[0..1]; tradeDate: StrictDate[0..1]; bookedAt: DateTime[0..1]; qty: Integer[0..1]; price: Decimal[0..1]; notional: Decimal[0..1]; pnl: Float[0..1]; hedged: Boolean[0..1]; deskHead: String[0..1]; desk: String[0..1]; }

###Mapping
Mapping ${own}::Mapped
(
  *${own}::Trade: Relational
  {
    ~primaryKey ( [${own}::DB]${own}.TRADE_NOW.ID )
    ~mainTable [${own}::DB]${own}.TRADE_NOW
    id: [${own}::DB]${own}.TRADE_NOW.ID, symbol: [${own}::DB]${own}.TRADE_NOW.SYMBOL, region: [${own}::DB]${own}.TRADE_NOW.REGION, desk: [${own}::DB]${own}.TRADE_NOW.DESK,
    tradeDate: [${own}::DB]${own}.TRADE_NOW.TRADE_DATE, bookedAt: [${own}::DB]${own}.TRADE_NOW.BOOKED_AT, qty: [${own}::DB]${own}.TRADE_NOW.QTY, price: [${own}::DB]${own}.TRADE_NOW.PRICE,
    notional: [${own}::DB]${own}.TRADE_NOW.NOTIONAL, pnl: [${own}::DB]${own}.TRADE_NOW.PNL, hedged: [${own}::DB]${own}.TRADE_NOW.HEDGED,
    deskHead: [${own}::DB]@TradeDesk | ${own}.DESK.HEAD
  }
)

###Connection
${connection(`${own}::On`, `${own}::DB`)}

###Runtime
Runtime ${own}::RT { mappings: [ ${own}::Mapped ]; connections: [ ${own}::DB: [ db: ${own}::On ] ]; }

###DataSpace
DataSpace ${own}::Space
{
  executionContexts: [ { name: 'main'; title: 'Main'; mapping: ${own}::Mapped; defaultRuntime: ${own}::RT; } ];
  defaultExecutionContext: 'main';
  title: 'The desk';
}
`;
