package com.cjdesign.lemon.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "vehicles")
data class Vehicle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val make: String,
    val year: String,
    val model: String,
    /** Optional engine/trim details, e.g. "2.4L L4, Automatic". */
    val engineNote: String? = null,
    /** Optional free-form notes (VIN, issues, etc.). */
    val notes: String? = null,
    /** Site path of this vehicle's manual, resolved when the vehicle was saved, e.g. "Honda/2005/Accord DX, Standard". */
    val manualPath: String? = null,
    /** Source database of the manual: "CHARM" or "LEMON" (null for legacy entries). */
    val database: String? = null,
    val isPrimary: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Site path of the bookmarked page/section, e.g. "Honda/2005/Accord DX, Standard/Repair and Diagnosis". */
    val path: String,
    val title: String,
    /** Vehicle this bookmark belongs to, if any. */
    val vehicleId: Long? = null,
    /** Optional user label/note. */
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface VehicleDao {
    @Query("SELECT * FROM vehicles ORDER BY isPrimary DESC, make, year, model")
    fun observeAll(): Flow<List<Vehicle>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(vehicle: Vehicle): Long

    @Update
    suspend fun update(vehicle: Vehicle)

    @Delete
    suspend fun delete(vehicle: Vehicle)

    @Query("UPDATE vehicles SET isPrimary = 0")
    suspend fun clearPrimary()

    @Query("UPDATE vehicles SET isPrimary = :primary WHERE id = :id")
    suspend fun setPrimary(id: Long, primary: Boolean)

    @Query("SELECT * FROM vehicles WHERE id = :id")
    suspend fun getById(id: Long): Vehicle?
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Bookmark>>

    @Query(
        "SELECT b.* FROM bookmarks b LEFT JOIN vehicles v ON b.vehicleId = v.id " +
            "WHERE (:vehicleId IS NULL OR b.vehicleId = :vehicleId) ORDER BY b.createdAt DESC"
    )
    fun observeForVehicle(vehicleId: Long?): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE path LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%' OR note LIKE '%' || :query || '%' ORDER BY createdAt DESC")
    fun search(query: String): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bookmark: Bookmark): Long

    @Update
    suspend fun update(bookmark: Bookmark)

    @Delete
    suspend fun delete(bookmark: Bookmark)

    @Query("SELECT COUNT(*) FROM bookmarks WHERE path = :path")
    suspend fun countForPath(path: String): Int
}

@Database(entities = [Vehicle::class, Bookmark::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vehicleDao(): VehicleDao
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lemon.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build().also { INSTANCE = it }
            }

        /** v1 -> v2: vehicles gain the CHARM/LEMON database column. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vehicles ADD COLUMN database TEXT")
            }
        }
    }
}