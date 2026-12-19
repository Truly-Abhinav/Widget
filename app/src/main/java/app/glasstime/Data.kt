package app.glasstime

import android.content.Context
import androidx.room.*

@Entity(tableName = "app_daily", primaryKeys = ["day", "pkg"])
data class AppDaily(val day: Long, val pkg: String, val fgMs: Long, val launches: Int)

@Entity(tableName = "hour_daily", primaryKeys = ["day", "hour"])
data class HourDaily(val day: Long, val hour: Int, val ms: Long)

@Dao
abstract class UsageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertApps(rows: List<AppDaily>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertHours(rows: List<HourDaily>)

    @Query("DELETE FROM app_daily WHERE day = :day")
    abstract suspend fun clearApps(day: Long)

    @Query("DELETE FROM hour_daily WHERE day = :day")
    abstract suspend fun clearHours(day: Long)

    @Query("SELECT * FROM app_daily WHERE day BETWEEN :from AND :to")
    abstract suspend fun apps(from: Long, to: Long): List<AppDaily>

    @Query("SELECT * FROM hour_daily WHERE day BETWEEN :from AND :to")
    abstract suspend fun hours(from: Long, to: Long): List<HourDaily>

    @Query("SELECT MIN(day) FROM hour_daily")
    abstract suspend fun firstDay(): Long?

    @Transaction
    open suspend fun replaceDay(day: Long, apps: List<AppDaily>, hours: List<HourDaily>) {
        clearApps(day)
        clearHours(day)
        insertApps(apps)
        insertHours(hours)
    }
}

@Database(entities = [AppDaily::class, HourDaily::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): UsageDao

    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(ctx: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "usage.db")
                .build().also { instance = it }
        }
    }
}
