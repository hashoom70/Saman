package ir.hashoom.saman.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.hashoom.saman.core.Priority
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lists", indices = [Index("uuid", unique = true)])
data class TaskList(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(TaskList::class, ["id"], ["listId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("uuid", unique = true), Index("listId"), Index("priority")],
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val title: String,
    val note: String = "",
    val listId: Long? = null,
    val priority: Priority = Priority.UNPRIORITIZED,
    val dueDay: Long? = null,
    val reminderAt: Long? = null,
    val myDay: Long? = null,
    val delegatedTo: String = "",
    val completedAt: Long? = null,
    val archivedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "steps",
    foreignKeys = [ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Step(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val done: Boolean = false,
)

/** Priority and list changes, kept so later monthly reports are not rewritten by new edits. */
@Entity(
    tableName = "changes",
    foreignKeys = [ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Change(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val field: String,
    val oldValue: String?,
    val newValue: String?,
    val at: Long = System.currentTimeMillis(),
)

@Dao
interface AppDao {
    @Query("SELECT * FROM lists ORDER BY position, id") fun lists(): Flow<List<TaskList>>
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC, id DESC") fun tasks(): Flow<List<Task>>
    @Query("SELECT * FROM steps ORDER BY id") fun steps(): Flow<List<Step>>

    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun task(id: Long): Task?
    @Query("SELECT * FROM tasks WHERE reminderAt IS NOT NULL AND completedAt IS NULL AND archivedAt IS NULL")
    suspend fun tasksWithReminder(): List<Task>

    @Insert suspend fun insert(list: TaskList): Long
    @Update suspend fun update(list: TaskList)
    @Delete suspend fun delete(list: TaskList)
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM lists") suspend fun nextPosition(): Int
    @Query("SELECT * FROM tasks WHERE listId = :listId") suspend fun tasksIn(listId: Long): List<Task>

    @Insert suspend fun insert(task: Task): Long
    @Update suspend fun update(task: Task)
    @Delete suspend fun delete(task: Task)

    @Insert suspend fun insert(step: Step): Long
    @Update suspend fun update(step: Step)
    @Delete suspend fun delete(step: Step)

    @Insert suspend fun insert(change: Change)
}

@Database(entities = [TaskList::class, Task::class, Step::class, Change::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val defaultLists = listOf(
            "خریدها", "ملاقات با افراد", "کارهای اینترنتی", "یادگیری و دغدغه‌ها",
            "تغییر عادت‌ها", "تجربیات و آموخته‌ها", "پروژه‌ها",
        )

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "saman.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        defaultLists.forEachIndexed { index, name ->
                            db.execSQL(
                                "INSERT INTO lists (uuid, name, position) VALUES (?, ?, ?)",
                                arrayOf<Any>(UUID.randomUUID().toString(), name, index),
                            )
                        }
                    }
                })
                .build()
                .also { instance = it }
        }
    }
}
