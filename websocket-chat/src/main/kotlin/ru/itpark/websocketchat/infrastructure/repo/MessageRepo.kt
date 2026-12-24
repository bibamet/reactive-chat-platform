package ru.itpark.websocketchat.infrastructure.repo

import kotlinx.coroutines.flow.Flow
import org.springframework.data.domain.Limit
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository
import ru.itpark.websocketchat.domain.message.Message

@Repository
interface MessageRepo : CoroutineCrudRepository<Message, Long> {
    @Query(
        """
            select *
        from messages
        where chat_id = :chatId
        order by id desc
        limit :rowsLimit
    """
    )
    fun getLastRowsByChatId(chatId: Long, rowsLimit: Int): Flow<Message>
    suspend fun findAllByChatId(chatId: Long): List<Message>
}