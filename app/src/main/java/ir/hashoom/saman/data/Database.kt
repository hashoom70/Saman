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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.core.Repeat
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lists", indices = [Index("uuid", unique = true)])
data class TaskList(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val position: Int,
    val icon: String = "",
    /** ARGB, or 0 for the app accent. */
    val color: Long = 0,
    /** Set for a subgroup of another list. Only one level. */
    val parentId: Long? = null,
    /** A sort code chosen for this list; empty means newest first. */
    val sort: String = "",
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
    val sourceList: String = "",
    val sourceId: String = "",
    val fingerprint: String = "",
    val batchId: Long? = null,
    val inbox: Boolean = false,
    val important: Boolean = false,
    val repeat: Repeat = Repeat.NONE,
    val repeatAnchor: Int = 0,
    val goalId: Long? = null,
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

@Entity(tableName = "batches")
data class Batch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val added: Int,
    val skipped: Int,
    val at: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val taskId: Long,
    val name: String,
    val mime: String,
)

enum class GoalType(val title: String) { ROUTINE("روتین"), SKILL("یادگیری"), PROJECT("پروژه") }

/** target: times per week for a routine, total hours for a skill, unused for a project. */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val type: GoalType,
    val title: String,
    val target: Int = 0,
    val startDay: Long,
    val endDay: Long? = null,
    val parentId: Long? = null,
)

@Entity(
    tableName = "stages",
    foreignKeys = [ForeignKey(Goal::class, ["id"], ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goalId")],
)
data class Stage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val title: String,
    val weight: Int = 1,
    val done: Boolean = false,
)

/** amount: 1 per routine occurrence, minutes for a learning session. */
@Entity(
    tableName = "goal_logs",
    foreignKeys = [ForeignKey(Goal::class, ["id"], ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goalId")],
)
data class GoalLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val day: Long,
    val amount: Int,
)

@Dao
interface AppDao {
    @Query("SELECT * FROM changes ORDER BY at, id") fun changes(): Flow<List<Change>>
    @Query("SELECT * FROM batches ORDER BY at DESC") fun batches(): Flow<List<Batch>>
    @Query("SELECT * FROM attachments ORDER BY id") fun attachments(): Flow<List<Attachment>>
    @Query("SELECT * FROM goals ORDER BY id") fun goals(): Flow<List<Goal>>
    @Query("SELECT * FROM stages ORDER BY id") fun stages(): Flow<List<Stage>>
    @Query("SELECT * FROM goal_logs ORDER BY day, id") fun goalLogs(): Flow<List<GoalLog>>

    @Query("SELECT * FROM lists ORDER BY position, id") suspend fun allLists(): List<TaskList>
    @Query("SELECT * FROM tasks ORDER BY id") suspend fun allTasks(): List<Task>
    @Query("SELECT * FROM steps ORDER BY id") suspend fun allSteps(): List<Step>
    @Query("SELECT * FROM changes ORDER BY id") suspend fun allChanges(): List<Change>
    @Query("SELECT * FROM attachments ORDER BY id") suspend fun allAttachments(): List<Attachment>
    @Query("SELECT * FROM goals ORDER BY id") suspend fun allGoals(): List<Goal>
    @Query("SELECT * FROM stages ORDER BY id") suspend fun allStages(): List<Stage>
    @Query("SELECT * FROM goal_logs ORDER BY id") suspend fun allGoalLogs(): List<GoalLog>
    @Query("SELECT * FROM attachments WHERE taskId = :taskId") suspend fun attachmentsOf(taskId: Long): List<Attachment>

    @Insert suspend fun insert(batch: Batch): Long
    @Update suspend fun update(batch: Batch)
    @Query("DELETE FROM batches WHERE id = :id") suspend fun deleteBatch(id: Long)
    @Query("SELECT id FROM tasks WHERE batchId = :batchId") suspend fun tasksOfBatch(batchId: Long): List<Long>

    @Insert suspend fun insert(attachment: Attachment): Long
    @Delete suspend fun delete(attachment: Attachment)
    @Insert suspend fun insert(goal: Goal): Long
    @Delete suspend fun delete(goal: Goal)
    @Query("UPDATE tasks SET goalId = NULL WHERE goalId = :goalId") suspend fun unlinkGoal(goalId: Long)
    @Query("UPDATE goals SET parentId = NULL WHERE parentId = :goalId") suspend fun unlinkChildren(goalId: Long)
    @Insert suspend fun insert(stage: Stage): Long
    @Update suspend fun update(stage: Stage)
    @Delete suspend fun delete(stage: Stage)
    @Insert suspend fun insert(log: GoalLog): Long
    @Delete suspend fun delete(log: GoalLog)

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

private val migration1to2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf(
            "sourceList TEXT NOT NULL DEFAULT ''",
            "sourceId TEXT NOT NULL DEFAULT ''",
            "fingerprint TEXT NOT NULL DEFAULT ''",
            "batchId INTEGER",
            "inbox INTEGER NOT NULL DEFAULT 0",
            "important INTEGER NOT NULL DEFAULT 0",
            "repeat TEXT NOT NULL DEFAULT 'NONE'",
            "repeatAnchor INTEGER NOT NULL DEFAULT 0",
            "goalId INTEGER",
        ).forEach { db.execSQL("ALTER TABLE tasks ADD COLUMN $it") }

        val id = "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"
        fun cascade(column: String, table: String) =
            "FOREIGN KEY(`$column`) REFERENCES `$table`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE"
        db.execSQL("CREATE TABLE `batches` ($id, `name` TEXT NOT NULL, `added` INTEGER NOT NULL, `skipped` INTEGER NOT NULL, `at` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE `attachments` ($id, `uuid` TEXT NOT NULL, `taskId` INTEGER NOT NULL, `name` TEXT NOT NULL, `mime` TEXT NOT NULL, ${cascade("taskId", "tasks")})")
        db.execSQL("CREATE INDEX `index_attachments_taskId` ON `attachments` (`taskId`)")
        db.execSQL("CREATE TABLE `goals` ($id, `uuid` TEXT NOT NULL, `type` TEXT NOT NULL, `title` TEXT NOT NULL, `target` INTEGER NOT NULL, `startDay` INTEGER NOT NULL, `endDay` INTEGER, `parentId` INTEGER)")
        db.execSQL("CREATE TABLE `stages` ($id, `goalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `weight` INTEGER NOT NULL, `done` INTEGER NOT NULL, ${cascade("goalId", "goals")})")
        db.execSQL("CREATE INDEX `index_stages_goalId` ON `stages` (`goalId`)")
        db.execSQL("CREATE TABLE `goal_logs` ($id, `goalId` INTEGER NOT NULL, `day` INTEGER NOT NULL, `amount` INTEGER NOT NULL, ${cascade("goalId", "goals")})")
        db.execSQL("CREATE INDEX `index_goal_logs_goalId` ON `goal_logs` (`goalId`)")
    }
}

private val migration2to3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE lists ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE lists ADD COLUMN color INTEGER NOT NULL DEFAULT 0")
        defaultLists.forEach { (name, icon) ->
            db.execSQL("UPDATE lists SET icon = ? WHERE name = ?", arrayOf<Any>(icon, name))
        }
    }
}

private val migration3to4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE lists ADD COLUMN parentId INTEGER")
        db.execSQL("ALTER TABLE lists ADD COLUMN sort TEXT NOT NULL DEFAULT ''")
    }
}

private val defaultLists = listOf(
    "خریدها" to "🛒", "ملاقات با افراد" to "🤝", "کارهای اینترنتی" to "🌐", "یادگیری و دغدغه‌ها" to "📚",
    "تغییر عادت‌ها" to "🔁", "تجربیات و آموخته‌ها" to "💡", "پروژه‌ها" to "🚀",
)

@Database(
    entities = [
        TaskList::class, Task::class, Step::class, Change::class, Batch::class,
        Attachment::class, Goal::class, Stage::class, GoalLog::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "saman.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        defaultLists.forEachIndexed { index, (name, icon) ->
                            db.execSQL(
                                "INSERT INTO lists (uuid, name, position, icon, color, sort) VALUES (?, ?, ?, ?, 0, '')",
                                arrayOf<Any>(UUID.randomUUID().toString(), name, index, icon),
                            )
                        }
                    }
                })
                .addMigrations(migration1to2, migration2to3, migration3to4)
                .build()
                .also { instance = it }
        }
    }
}
