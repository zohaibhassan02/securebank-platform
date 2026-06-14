// Mongo init script — runs once on first container start (empty data dir).
// Creates the per-service databases so they exist before any service connects.
// A database in MongoDB only materializes once it holds data, so we create a
// throwaway `_init` collection in each to force creation.
const databases = ['auth_db', 'wallet_db', 'transaction_db'];

for (const name of databases) {
    const target = db.getSiblingDB(name);
    target.createCollection('_init');
    print(`[init-databases] ensured database exists: ${name}`);
}
