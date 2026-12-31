# The text for the pull request to Apache Polaris

The patch is `commit-transaction.patch`, beside this file. It is the owner's to send: Polaris wants a person as its author, who has read it and
understands it, and this session could not push to their project. How: fork `apache/polaris`, apply the patch on a branch, open the pull
request with the text below. Made on 28 December against the `main` of that day; all 14,224 of the Polaris tests that were run passed (the
full permission tests among them).

Why it matters here: until Polaris takes it, a team that loads several tables in one commit needs the right to make tables too, so it can
make tables lite knows nothing of.

---

Title: Do not require TABLE_CREATE to commit changes to several tables

`POST .../transactions/commit` requires `TABLE_CREATE` as well as `TABLE_WRITE_PROPERTIES` on every
table it changes. A single-table update requires only `TABLE_WRITE_PROPERTIES`.

`TABLE_CREATE` is never used by this call: a change that would create a table (`assert-create`) is
rejected with 400. But because `TABLE_CREATE` cannot be granted on a table, a principal that only loads
data into existing tables has to be given the right to create tables in the whole namespace, just to
commit to several of them at once.

This change makes `COMMIT_TRANSACTION` require `TABLE_WRITE_PROPERTIES` on each table, in the built-in
authorizer and in the Ranger one. A transaction that would create a table is still rejected. The
existing TODO about per-change privileges is replaced by a shorter one, for when creating tables in a
transaction becomes supported.

Tests:

- `testCommitTransactionPrivileges` and `testCommitTransactionMixedPermissions` now expect success
  without `TABLE_CREATE`.
- `testCommitTransactionCannotCreateTable` is new: `assert-create` is rejected with 400 for a principal
  that has only `TABLE_WRITE_PROPERTIES`.
- Tried by hand on 1.10.0 with DuckDB: a principal with only `TABLE_READ_DATA` and `TABLE_WRITE_DATA`
  on three tables commits to all three in one transaction, cannot create a table, and is refused when
  the transaction includes a table it has no privilege on.

AI usage: the change, its tests and this description were drafted with Claude Code; I reviewed all of it.
