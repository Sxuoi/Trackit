package id.trackit.data

import androidx.sqlite.SQLITE_DATA_BLOB
import androidx.sqlite.SQLITE_DATA_FLOAT
import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLITE_DATA_TEXT
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

private typealias Row = Map<String, Any?>

class MigrationTest {
    private val schemas = File("schemas/id.trackit.data.TrackitDatabase").listFiles().orEmpty()
        .filter { it.extension == "json" }
        .associate { it.nameWithoutExtension.toInt() to JSONObject(it.readText()).getJSONObject("database") }

    @Test
    fun releasedSchemasNeverChange() {
        val released = mapOf(1 to "df0224e9291b5022eda520ffe16e52bf")
        for ((version, hash) in released) {
            assertEquals(
                "Please raise DATABASE_VERSION instead of editing released schema $version.json",
                hash,
                schemas[version]?.getString("identityHash"),
            )
        }
    }

    @Test
    fun newestSchemaMatchesTheDatabaseVersion() {
        assertEquals(DATABASE_VERSION, schemas.keys.maxOrNull())
        for ((version, schema) in schemas) {
            assertEquals("$version.json", version, schema.getInt("version"))
        }
    }

    @Test
    fun everyReleasedVersionKeepsItsHistory() {
        val newest = schemas.getValue(DATABASE_VERSION)
        val driver = BundledSQLiteDriver()
        driver.open(":memory:").use { fresh ->
            fresh.createSchema(newest)
            for ((version, schema) in schemas) {
                driver.open(":memory:").use { db ->
                    db.createSchema(schema)
                    val entities = schema.objects("entities").associateBy { it.getString("tableName") }
                    db.seed(entities)
                    val before = entities.keys.associateWith { db.rows("SELECT * FROM ${identifier(it)}") }

                    db.upgrade(version, newest, fresh)
                    assertEquals("Foreign keys from v$version", emptyList<Row>(), db.rows("PRAGMA foreign_key_check"))
                    for ((table, entity) in entities) {
                        val key = entity.getJSONObject("primaryKey").strings("columnNames")
                        val after = db.rows("SELECT * FROM ${identifier(table)}")
                        assertHistory("v$version $table", key, before.getValue(table), after)
                    }
                }
            }
        }
    }

    private fun SQLiteConnection.createSchema(schema: JSONObject) {
        transaction {
            for (entity in schema.objects("entities")) {
                val table = entity.getString("tableName")
                execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                for (index in entity.objects("indices")) {
                    execSQL(index.getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            setVersion(schema)
        }
        execSQL("PRAGMA foreign_keys = ON")
    }

    private fun SQLiteConnection.setVersion(schema: JSONObject) {
        schema.strings("setupQueries").forEach { execSQL(it) }
        execSQL("PRAGMA user_version = ${schema.getInt("version")}")
    }

    private fun SQLiteConnection.upgrade(version: Int, newest: JSONObject, fresh: SQLiteConnection) {
        // Room enables foreign keys in onOpen, after the upgrade transaction on a new connection.
        execSQL("PRAGMA foreign_keys = OFF")
        transaction {
            for (start in version until DATABASE_VERSION) {
                val migration = MIGRATIONS.singleOrNull { it.startVersion == start && it.endVersion == start + 1 }
                checkNotNull(migration) { "Missing or duplicate migration from $start to ${start + 1} in MIGRATIONS" }
                migration.migrate(this)
            }
            assertSchema(version, fresh)
            if (version < DATABASE_VERSION) setVersion(newest)
        }
        execSQL("PRAGMA foreign_keys = ON")
    }

    private fun SQLiteConnection.transaction(block: () -> Unit) {
        execSQL("BEGIN EXCLUSIVE TRANSACTION")
        try {
            block()
            execSQL("COMMIT")
        } catch (failure: Throwable) {
            execSQL("ROLLBACK")
            throw failure
        }
    }

    private fun SQLiteConnection.seed(entities: Map<String, JSONObject>) {
        val fields = entities.mapValues { (_, entity) -> entity.objects("fields") }
        val columnIds = fields.flatMap { (table, columns) ->
            columns.map { table to it.getString("columnName") }
        }.withIndex().associate { it.value to it.index + 1 }

        transaction {
            execSQL("PRAGMA defer_foreign_keys = ON")
            for ((table, entity) in entities) {
                seedTable(table, fields.getValue(table), entity.objects("foreignKeys"), columnIds)
            }
        }
    }

    private fun SQLiteConnection.seedTable(
        table: String,
        columns: List<JSONObject>,
        foreignKeys: List<JSONObject>,
        columnIds: Map<Pair<String, String>, Int>,
    ) {
        val references = foreignKeys.flatMap { key ->
            key.strings("columns").zip(key.strings("referencedColumns")).map { (child, parent) ->
                child to (key.getString("table") to parent)
            }
        }.toMap()
        val names = columns.joinToString { identifier(it.getString("columnName")) }
        val parameters = columns.joinToString { "?" }
        prepare("INSERT INTO ${identifier(table)} ($names) VALUES ($parameters)").use { insert ->
            for (row in 1..3) {
                columns.forEachIndexed { index, field ->
                    if (row == 1 && !field.optBoolean("notNull")) {
                        insert.bindNull(index + 1)
                    } else {
                        val name = field.getString("columnName")
                        val parent = references[name]
                        val id = columnIds.getValue(parent ?: (table to name))
                        val sample = if (parent?.first == table && row > 1) row - 1 else row
                        insert.bindSample(index + 1, field.getString("affinity"), id * 100 + sample)
                    }
                }
                insert.step()
                insert.reset()
            }
        }
    }

    private fun SQLiteStatement.bindSample(index: Int, affinity: String, value: Int) {
        when (affinity) {
            "INTEGER", "NUMERIC" -> bindInt(index, value)
            "REAL" -> bindDouble(index, value + 0.25)
            "TEXT" -> bindText(index, "sample-$value")
            "BLOB" -> bindBlob(index, value.toString().encodeToByteArray())
            else -> error("Unknown affinity $affinity")
        }
    }

    private fun SQLiteConnection.assertSchema(version: Int, fresh: SQLiteConnection) {
        val tables = "SELECT name FROM sqlite_schema WHERE type = 'table' AND name NOT GLOB 'sqlite_*' ORDER BY name"
        val expected = fresh.rows(tables)
        assertEquals("Tables from v$version", expected, rows(tables))
        for (row in expected) {
            val table = row.getValue("name") as String
            val name = table.replace("'", "''")
            val columns = "SELECT name, type, `notnull`, pk, dflt_value FROM pragma_table_info('$name') ORDER BY name"
            val indices = """
                SELECT i.name, i.`unique`, i.origin, i.partial, x.seqno, x.name AS columnName, x.`desc`, x.coll
                FROM pragma_index_list('$name') i JOIN pragma_index_xinfo(i.name) x
                WHERE x.`key` = 1 ORDER BY i.name, x.seqno
            """.trimIndent()
            val keys = "PRAGMA foreign_key_list('$name')"
            assertEquals("v$version $table columns", fresh.rows(columns), rows(columns))
            assertEquals("v$version $table indices", fresh.rows(indices), rows(indices))
            assertEquals("v$version $table foreign keys", fresh.rows(keys), rows(keys))
        }
    }

    private fun assertHistory(label: String, key: List<String>, before: List<Row>, after: List<Row>) {
        assertEquals("$label row count", before.size, after.size)
        val byKey = after.associateBy { row -> key.map { row.getValue(it) } }
        for (row in before) {
            val id = key.map { row.getValue(it) }
            val migrated = checkNotNull(byKey[id]) { "$label lost primary key $id" }
            for (column in row.keys.intersect(migrated.keys)) {
                assertEquals("$label $id $column", row[column], migrated[column])
            }
        }
    }

    private fun SQLiteConnection.rows(sql: String): List<Row> = prepare(sql).use { statement ->
        val names = statement.getColumnNames()
        buildList {
            while (statement.step()) {
                add(names.mapIndexed { i, name -> name to statement.value(i) }.toMap())
            }
        }
    }

    private fun SQLiteStatement.value(index: Int): Any? = when (getColumnType(index)) {
        SQLITE_DATA_NULL -> null
        SQLITE_DATA_INTEGER -> getLong(index)
        SQLITE_DATA_FLOAT -> getDouble(index)
        SQLITE_DATA_TEXT -> getText(index)
        SQLITE_DATA_BLOB -> getBlob(index).toList()
        else -> error("Unknown column type for ${getColumnName(index)}")
    }

    private fun identifier(name: String) = "`${name.replace("`", "``")}`"

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val array = optJSONArray(key) ?: return emptyList()
        return List(array.length()) { array.getJSONObject(it) }
    }

    private fun JSONObject.strings(key: String): List<String> {
        val array = getJSONArray(key)
        return List(array.length()) { array.getString(it) }
    }
}
