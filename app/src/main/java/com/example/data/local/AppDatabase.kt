package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.ChatMessage
import com.example.data.MessageSender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.io.File

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val supportedLanguages: String,
    val sourceType: String, // "DOWNLOADED" or "IMPORTED"
    val catalogId: String? = null,
    val isActive: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val sender: String,
    val text: String,
    val modelLabel: String,
    val isError: Boolean,
    val timestampMillis: Long,
)

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY isActive DESC, addedAtMillis DESC")
    fun observeAllModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveModel(): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LocalModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Query("UPDATE local_models SET isActive = 0")
    suspend fun deactivateAll()

    @Query("UPDATE local_models SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: String)

    @Transaction
    suspend fun setActiveModel(id: String) {
        deactivateAll()
        markActive(id)
    }

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatHistoryDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestampMillis ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(entity: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Database(
    entities = [LocalModelEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun localModelDao(): LocalModelDao
    abstract fun chatHistoryDao(): ChatHistoryDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dk_jarvis_ai.db",
                ).build().also { instance = it }
            }
        }
    }
}

interface LocalModelRepository {
    val models: Flow<List<LocalModelEntity>>
    suspend fun getActiveModel(): LocalModelEntity?
    suspend fun getModelById(id: String): LocalModelEntity?
    suspend fun saveModel(model: LocalModelEntity)
    suspend fun setActiveModel(id: String)
    suspend fun deactivateAll()
    suspend fun deleteModel(id: String): Boolean
}

class RoomLocalModelRepository(private val dao: LocalModelDao) : LocalModelRepository {
    override val models: Flow<List<LocalModelEntity>> = dao.observeAllModels()

    override suspend fun getActiveModel(): LocalModelEntity? = dao.getActiveModel()

    override suspend fun getModelById(id: String): LocalModelEntity? = dao.getById(id)

    override suspend fun saveModel(model: LocalModelEntity) = dao.upsert(model)

    override suspend fun setActiveModel(id: String) = dao.setActiveModel(id)

    override suspend fun deactivateAll() = dao.deactivateAll()

    override suspend fun deleteModel(id: String): Boolean {
        val existing = dao.getById(id) ?: return false
        val file = File(existing.filePath)
        if (file.exists()) {
            file.delete()
        }
        dao.deleteById(id)
        return true
    }
}

class InMemoryLocalModelRepository(
    initial: List<LocalModelEntity> = emptyList(),
) : LocalModelRepository {
    private val state = MutableStateFlow(initial)
    override val models: Flow<List<LocalModelEntity>> = state.asStateFlow()

    override suspend fun getActiveModel(): LocalModelEntity? =
        state.value.firstOrNull { it.isActive }

    override suspend fun getModelById(id: String): LocalModelEntity? =
        state.value.firstOrNull { it.id == id }

    override suspend fun saveModel(model: LocalModelEntity) {
        val list = state.value.filterNot { it.id == model.id } + model
        state.value = list.sortedWith(compareByDescending<LocalModelEntity> { it.isActive }.thenByDescending { it.addedAtMillis })
    }

    override suspend fun setActiveModel(id: String) {
        state.value = state.value.map { it.copy(isActive = it.id == id) }
            .sortedWith(compareByDescending<LocalModelEntity> { it.isActive }.thenByDescending { it.addedAtMillis })
    }

    override suspend fun deactivateAll() {
        state.value = state.value.map { it.copy(isActive = false) }
    }

    override suspend fun deleteModel(id: String): Boolean {
        val existed = state.value.any { it.id == id }
        state.value = state.value.filterNot { it.id == id }
        return existed
    }
}

interface ChatHistoryRepository {
    val messages: Flow<List<ChatMessage>>
    suspend fun saveMessage(message: ChatMessage)
    suspend fun clearHistory()
}

class RoomChatHistoryRepository(private val dao: ChatHistoryDao) : ChatHistoryRepository {
    override val messages: Flow<List<ChatMessage>> = dao.observeMessages().map { list ->
        list.map { entity ->
            ChatMessage(
                id = entity.id,
                sender = if (entity.sender == MessageSender.USER.name) MessageSender.USER else MessageSender.ASSISTANT,
                text = entity.text,
                modelLabel = entity.modelLabel,
                isError = entity.isError,
                timestampMillis = entity.timestampMillis,
            )
        }
    }

    override suspend fun saveMessage(message: ChatMessage) {
        dao.upsertMessage(
            ChatMessageEntity(
                id = message.id,
                sender = message.sender.name,
                text = message.text,
                modelLabel = message.modelLabel,
                isError = message.isError,
                timestampMillis = message.timestampMillis,
            ),
        )
    }

    override suspend fun clearHistory() {
        dao.clearAll()
    }
}

class InMemoryChatHistoryRepository : ChatHistoryRepository {
    private val state = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: Flow<List<ChatMessage>> = state.asStateFlow()

    override suspend fun saveMessage(message: ChatMessage) {
        val current = state.value.toMutableList()
        val index = current.indexOfFirst { it.id == message.id }
        if (index >= 0) {
            current[index] = message
        } else {
            current.add(message)
        }
        state.value = current
    }

    override suspend fun clearHistory() {
        state.value = emptyList()
    }
}
