package eu.kanade.tachiyomi.di

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.execSQL
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteConcurrencyModel
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteConfiguration
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteConnectionFactory
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDatabaseType
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDriver

internal fun createLibraryDriver(
    databaseType: AndroidxSqliteDatabaseType,
    schema: SqlSchema<QueryResult.AsyncValue<Unit>>,
    name: String,
    readers: Int,
    recoveryOnly: Boolean,
    recoveryWrites: Boolean,
): SqlDriver {
    val readOnly = recoveryOnly && !recoveryWrites
    return AndroidxSqliteDriver(
        connectionFactory = object : AndroidxSqliteConnectionFactory {
            override val driver = BundledSQLiteDriver()

            override fun createConnection(name: String): SQLiteConnection {
                val connection = if (readOnly) driver.open(name, SQLITE_OPEN_READONLY) else driver.open(name)
                try {
                    connection.execSQL("PRAGMA busy_timeout = 3000")
                    if (readOnly) connection.execSQL("PRAGMA query_only = ON")
                    return if (recoveryOnly) RecoveryConnection(connection) else connection
                } catch (error: Throwable) {
                    runCatching(connection::close).exceptionOrNull()?.let(error::addSuppressed)
                    throw error
                }
            }
        },
        databaseType = databaseType,
        schema = schema,
        configuration = AndroidxSqliteConfiguration(
            isForeignKeyConstraintsEnabled = !recoveryOnly,
            // Preserve upgrades of pre-existing databases; normal writes still enforce foreign keys.
            isForeignKeyConstraintsCheckedAfterCreateOrUpdate = false,
            concurrencyModel = if (recoveryOnly) {
                AndroidxSqliteConcurrencyModel.SingleReaderWriter()
            } else {
                AndroidxSqliteConcurrencyModel.MultipleReadersSingleWriter(isWal = true, walCount = readers)
            },
        ),
        onConfigure = {
            val version = executePragmaQuery("user_version", { cursor ->
                val version = if (cursor.next().value) cursor.getLong(0) else null
                QueryResult.Value(version ?: 0L)
            })
            check(version <= schema.version) { "Cannot downgrade $name from version $version to ${schema.version}" }
            if (readOnly) {
                check(version == schema.version) { "Recovery cannot initialize or migrate $name" }
            }
        },
    )
}

// Recovery retains the journal mode stored in the file instead of applying the driver's default.
private class RecoveryConnection(private val connection: SQLiteConnection) : SQLiteConnection by connection {
    override fun prepare(sql: String): SQLiteStatement =
        connection.prepare(if (sql == "PRAGMA journal_mode = WAL;") "PRAGMA journal_mode;" else sql)
}
