package id.trackit.data

import androidx.room.migration.Migration

/**
 * Every entity change needs a higher DATABASE_VERSION and a Migration here overriding
 * `migrate(connection: SQLiteConnection)` so the phone and MigrationTest run the same code.
 * Never use a destructive fallback. It deletes people's history.
 */
internal val MIGRATIONS: Array<Migration> = emptyArray()
