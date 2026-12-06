package com.localhf.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ConversationEntity(
    val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class MessageEntity(
    val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user" or "assistant"
    val content: String,
    val modelName: String? = null,
    val tokensPerSec: Float? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val imagePath: String? = null
)

data class LocalModelEntity(
    val modelId: String,
    val displayName: String,
    val repoId: String,
    val fileName: String,
    val localPath: String,
    val sizeBytes: Long,
    val quantization: String,
    val downloadedAt: Long = System.currentTimeMillis()
)

class ConversationDao(
    private val dbHelper: AppDatabase,
    private val trigger: MutableStateFlow<Int>
) {
    fun observeAll(): Flow<List<ConversationEntity>> = trigger.map { getAllSync() }

    private fun getAllSync(): List<ConversationEntity> = buildList {
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, title, createdAt, updatedAt FROM conversations ORDER BY updatedAt DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                add(
                    ConversationEntity(
                        id = c.getLong(0),
                        title = c.getString(1),
                        createdAt = c.getLong(2),
                        updatedAt = c.getLong(3)
                    )
                )
            }
        }
    }

    suspend fun getLatest(): ConversationEntity? = withContext(Dispatchers.IO) {
        getAllSync().firstOrNull()
    }

    suspend fun insert(conversation: ConversationEntity): Long = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("title", conversation.title)
            put("createdAt", conversation.createdAt)
            put("updatedAt", conversation.updatedAt)
        }
        val id = dbHelper.writableDatabase.insert("conversations", null, cv)
        trigger.value += 1
        id
    }

    suspend fun updateTitle(id: Long, title: String, updatedAt: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put("title", title)
                put("updatedAt", updatedAt)
            }
            dbHelper.writableDatabase.update("conversations", cv, "id = ?", arrayOf(id.toString()))
            trigger.value += 1
        }

    suspend fun touch(id: Long, updatedAt: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply { put("updatedAt", updatedAt) }
            dbHelper.writableDatabase.update("conversations", cv, "id = ?", arrayOf(id.toString()))
            trigger.value += 1
        }

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("messages", "conversationId = ?", arrayOf(id.toString()))
        dbHelper.writableDatabase.delete("conversations", "id = ?", arrayOf(id.toString()))
        trigger.value += 1
    }
}

class MessageDao(
    private val dbHelper: AppDatabase,
    private val trigger: MutableStateFlow<Int>
) {
    fun observeByConversation(conversationId: Long): Flow<List<MessageEntity>> =
        trigger.map { getByConversationSync(conversationId) }

    private fun getByConversationSync(conversationId: Long): List<MessageEntity> = buildList {
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, conversationId, role, content, modelName, tokensPerSec, createdAt, imagePath " +
                "FROM messages WHERE conversationId = ? ORDER BY createdAt ASC, id ASC",
            arrayOf(conversationId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                add(
                    MessageEntity(
                        id = c.getLong(0),
                        conversationId = c.getLong(1),
                        role = c.getString(2),
                        content = c.getString(3),
                        modelName = if (c.isNull(4)) null else c.getString(4),
                        tokensPerSec = if (c.isNull(5)) null else c.getFloat(5),
                        createdAt = c.getLong(6),
                        imagePath = if (c.isNull(7)) null else c.getString(7)
                    )
                )
            }
        }
    }

    suspend fun getByConversation(conversationId: Long): List<MessageEntity> =
        withContext(Dispatchers.IO) { getByConversationSync(conversationId) }

    suspend fun insert(message: MessageEntity): Long = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("conversationId", message.conversationId)
            put("role", message.role)
            put("content", message.content)
            if (message.modelName != null) put("modelName", message.modelName) else putNull("modelName")
            if (message.tokensPerSec != null) put("tokensPerSec", message.tokensPerSec) else putNull("tokensPerSec")
            put("createdAt", message.createdAt)
            if (message.imagePath != null) put("imagePath", message.imagePath) else putNull("imagePath")
        }
        val id = dbHelper.writableDatabase.insert("messages", null, cv)
        trigger.value += 1
        id
    }

    suspend fun updateOutput(
        id: Long,
        content: String,
        tokensPerSec: Float? = null,
        imagePath: String? = null
    ) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("content", content)
            if (tokensPerSec != null) put("tokensPerSec", tokensPerSec) else putNull("tokensPerSec")
            if (imagePath != null) put("imagePath", imagePath) else putNull("imagePath")
        }
        dbHelper.writableDatabase.update("messages", cv, "id = ?", arrayOf(id.toString()))
        trigger.value += 1
    }

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("messages", "id = ?", arrayOf(id.toString()))
        trigger.value += 1
    }

    suspend fun deleteAllForConversation(conversationId: Long) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("messages", "conversationId = ?", arrayOf(conversationId.toString()))
        trigger.value += 1
    }
}

class LocalModelDao(
    private val dbHelper: AppDatabase,
    private val trigger: MutableStateFlow<Int>
) {
    fun observeAll(): Flow<List<LocalModelEntity>> = trigger.map { getAllSync() }

    private fun getAllSync(): List<LocalModelEntity> = buildList {
        dbHelper.readableDatabase.rawQuery(
            "SELECT modelId, displayName, repoId, fileName, localPath, sizeBytes, quantization, downloadedAt " +
                "FROM local_models ORDER BY downloadedAt DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                add(
                    LocalModelEntity(
                        modelId = c.getString(0),
                        displayName = c.getString(1),
                        repoId = c.getString(2),
                        fileName = c.getString(3),
                        localPath = c.getString(4),
                        sizeBytes = c.getLong(5),
                        quantization = c.getString(6),
                        downloadedAt = c.getLong(7)
                    )
                )
            }
        }
    }

    suspend fun getAll(): List<LocalModelEntity> = withContext(Dispatchers.IO) { getAllSync() }

    suspend fun getById(modelId: String): LocalModelEntity? = withContext(Dispatchers.IO) {
        getAllSync().firstOrNull { it.modelId == modelId }
    }

    suspend fun getByPath(localPath: String): LocalModelEntity? = withContext(Dispatchers.IO) {
        getAllSync().firstOrNull { it.localPath == localPath }
    }

    suspend fun upsert(model: LocalModelEntity) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("modelId", model.modelId)
            put("displayName", model.displayName)
            put("repoId", model.repoId)
            put("fileName", model.fileName)
            put("localPath", model.localPath)
            put("sizeBytes", model.sizeBytes)
            put("quantization", model.quantization)
            put("downloadedAt", model.downloadedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict("local_models", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        trigger.value += 1
    }

    suspend fun deleteById(modelId: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("local_models", "modelId = ?", arrayOf(modelId))
        trigger.value += 1
    }
}

class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "pockethf.db", null, 2) {

    private val trigger = MutableStateFlow(0)
    private val convDao = ConversationDao(this, trigger)
    private val msgDao = MessageDao(this, trigger)
    private val modelDao = LocalModelDao(this, trigger)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS conversations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversationId INTEGER NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                modelName TEXT,
                tokensPerSec REAL,
                createdAt INTEGER NOT NULL,
                imagePath TEXT,
                FOREIGN KEY(conversationId) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_conversationId ON messages(conversationId)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_models (
                modelId TEXT PRIMARY KEY,
                displayName TEXT NOT NULL,
                repoId TEXT NOT NULL,
                fileName TEXT NOT NULL,
                localPath TEXT NOT NULL,
                sizeBytes INTEGER NOT NULL,
                quantization TEXT NOT NULL,
                downloadedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN imagePath TEXT") }
        }
    }

    fun conversationDao(): ConversationDao = convDao
    fun messageDao(): MessageDao = msgDao
    fun localModelDao(): LocalModelDao = modelDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: AppDatabase(context.applicationContext).also { instance = it }
            }
    }
}
