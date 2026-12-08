package ch.mcfx.urs.data

import ch.mcfx.urs.data.local.AssetCommentDao
import ch.mcfx.urs.data.local.AssetCommentEntity
import ch.mcfx.urs.data.local.AssetItemDao
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.AssetSetDao
import ch.mcfx.urs.data.local.AssetSetEntity
import ch.mcfx.urs.data.local.OutboxAssetCommentDeletePayload
import ch.mcfx.urs.data.local.OutboxAssetCommentPayload
import ch.mcfx.urs.data.local.OutboxAssetCommentUpdatePayload
import ch.mcfx.urs.data.local.OutboxAssetItemDeletePayload
import ch.mcfx.urs.data.local.OutboxAssetItemPayload
import ch.mcfx.urs.data.local.OutboxAssetItemUpdatePayload
import ch.mcfx.urs.data.local.OutboxAssetSetDeletePayload
import ch.mcfx.urs.data.local.OutboxAssetSetPayload
import ch.mcfx.urs.data.local.OutboxAssetSetUpdatePayload
import ch.mcfx.urs.data.local.OutboxDao
import ch.mcfx.urs.data.local.OutboxMutationEntity
import ch.mcfx.urs.data.local.SyncStatus
import ch.mcfx.urs.data.local.localIdStandIn
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.remote.AssetCommentDto
import ch.mcfx.urs.data.remote.AssetItemDto
import ch.mcfx.urs.data.remote.AssetSetDto
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.sync.PullCursorStore
import ch.mcfx.urs.data.sync.PullOutcome
import ch.mcfx.urs.data.sync.SyncManager
import ch.mcfx.urs.data.sync.pullCatching
import ch.mcfx.urs.data.sync.pullDelta
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The writable fields of an item. Empty [price]/[purchaseDate] mean "not given". */
data class AssetItemFields(
    val setId: String?,
    val brand: String,
    val model: String,
    val description: String,
    val price: String,
    val purchaseDate: String,
    val dealer: String,
    val category: AssetCategory,
    val location: String,
    val status: String,
    val tags: List<String>,
)

/**
 * Assets as items with optional sets (mcfx-urs/urs-android#141) — the same
 * offline-first Room+Outbox shape as [KanbanRepository]. An item that names a
 * set still waiting for its create is replayed after it (FIFO outbox order);
 * the set's stand-in id is resolved at replay time.
 */
class AssetRepository(
    private val api: UrsApi,
    private val itemDao: AssetItemDao,
    private val setDao: AssetSetDao,
    private val commentDao: AssetCommentDao,
    private val outboxDao: OutboxDao,
    private val syncManager: SyncManager,
    private val applicationScope: CoroutineScope,
    private val json: Json,
    private val cursorStore: PullCursorStore,
) {
    fun observeItems(): Flow<List<AssetItemEntity>> = itemDao.observeAll()

    fun observeSets(): Flow<List<AssetSetEntity>> = setDao.observeAll()

    fun observeComments(kind: String, parentId: String): Flow<List<AssetCommentEntity>> =
        commentDao.observeByParent(kind, parentId)

    suspend fun getItem(localId: Long): AssetItemEntity? = itemDao.getById(localId)

    suspend fun getSet(localId: Long): AssetSetEntity? = setDao.getById(localId)

    private suspend fun enqueue(type: String, payloadJson: String): Long =
        outboxDao.insert(OutboxMutationEntity(type = type, payloadJson = payloadJson, createdAt = System.currentTimeMillis()))

    private fun syncSoon() {
        applicationScope.launch { syncManager.syncNow() }
    }

    /** Creates a set offline-first and returns its publicId (a stand-in until synced). */
    suspend fun createSet(name: String, description: String): String {
        val outboxId = enqueue(
            OutboxMutationEntity.TYPE_CREATE_ASSET_SET,
            json.encodeToString(OutboxAssetSetPayload(name = name, description = description)),
        )
        val localId = setDao.upsert(AssetSetEntity(outboxId = outboxId, name = name, description = description, syncStatus = SyncStatus.PENDING))
        syncSoon()
        return localIdStandIn(localId)
    }

    suspend fun updateSet(localId: Long, name: String, description: String) {
        val current = setDao.getById(localId) ?: return
        setDao.upsert(current.copy(name = name, description = description, syncStatus = SyncStatus.PENDING))
        enqueue(
            OutboxMutationEntity.TYPE_UPDATE_ASSET_SET,
            json.encodeToString(OutboxAssetSetUpdatePayload(localSetId = localId, name = name, description = description)),
        )
        syncSoon()
    }

    /** Deletes a set; with [deleteItems] its items go too, otherwise they stay without a set. */
    suspend fun deleteSet(localId: Long, deleteItems: Boolean) {
        val current = setDao.getById(localId) ?: return
        val publicId = current.publicId
        if (deleteItems) {
            // Items of the set are deleted with it on the server; only unsynced ones need their own cleanup.
            itemDao.getBySetId(publicId).forEach { removeItemLocally(it) }
        } else {
            itemDao.replaceSetId(publicId, null)
        }
        commentDao.getByParent(AssetCommentEntity.KIND_SET, publicId).forEach { c -> c.outboxId?.let { outboxDao.delete(it) } }
        commentDao.deleteByParent(AssetCommentEntity.KIND_SET, publicId)
        current.outboxId?.let { outboxDao.delete(it) }
        setDao.delete(localId)

        val serverId = current.serverId ?: return
        enqueue(
            OutboxMutationEntity.TYPE_DELETE_ASSET_SET,
            json.encodeToString(OutboxAssetSetDeletePayload(serverId = serverId, deleteItems = deleteItems)),
        )
        syncSoon()
    }

    suspend fun createItem(fields: AssetItemFields) {
        val outboxId = enqueue(
            OutboxMutationEntity.TYPE_CREATE_ASSET_ITEM,
            json.encodeToString(
                OutboxAssetItemPayload(
                    setId = fields.setId, brand = fields.brand, model = fields.model, description = fields.description,
                    price = fields.price.ifBlank { null }, purchaseDate = fields.purchaseDate.ifBlank { null },
                    dealer = fields.dealer, category = fields.category.toRaw(), location = fields.location,
                    status = fields.status, tags = fields.tags,
                ),
            ),
        )
        itemDao.upsert(fields.toEntity(AssetItemEntity(outboxId = outboxId, category = fields.category, syncStatus = SyncStatus.PENDING)))
        syncSoon()
    }

    suspend fun updateItem(localId: Long, fields: AssetItemFields) {
        val current = itemDao.getById(localId) ?: return
        itemDao.upsert(fields.toEntity(current).copy(syncStatus = SyncStatus.PENDING))
        enqueue(
            OutboxMutationEntity.TYPE_UPDATE_ASSET_ITEM,
            json.encodeToString(
                OutboxAssetItemUpdatePayload(
                    localItemId = localId, setId = fields.setId, brand = fields.brand, model = fields.model,
                    description = fields.description, price = fields.price.ifBlank { null },
                    purchaseDate = fields.purchaseDate.ifBlank { null }, dealer = fields.dealer,
                    category = fields.category.toRaw(), location = fields.location, status = fields.status, tags = fields.tags,
                ),
            ),
        )
        syncSoon()
    }

    suspend fun deleteItem(localId: Long) {
        val current = itemDao.getById(localId) ?: return
        removeItemLocally(current)
        val serverId = current.serverId ?: return
        enqueue(OutboxMutationEntity.TYPE_DELETE_ASSET_ITEM, json.encodeToString(OutboxAssetItemDeletePayload(serverId = serverId)))
        syncSoon()
    }

    private suspend fun removeItemLocally(item: AssetItemEntity) {
        val publicId = item.publicId
        commentDao.getByParent(AssetCommentEntity.KIND_ITEM, publicId).forEach { c -> c.outboxId?.let { outboxDao.delete(it) } }
        commentDao.deleteByParent(AssetCommentEntity.KIND_ITEM, publicId)
        item.outboxId?.let { outboxDao.delete(it) }
        itemDao.delete(item.id)
    }

    suspend fun addComment(kind: String, parentId: String, text: String, date: String) {
        val outboxId = enqueue(
            OutboxMutationEntity.TYPE_CREATE_ASSET_COMMENT,
            json.encodeToString(OutboxAssetCommentPayload(parentKind = kind, parentId = parentId, text = text, date = date)),
        )
        commentDao.upsert(
            AssetCommentEntity(outboxId = outboxId, parentKind = kind, parentId = parentId, text = text, date = date, syncStatus = SyncStatus.PENDING),
        )
        syncSoon()
    }

    suspend fun updateComment(localId: Long, text: String, date: String) {
        commentDao.updateFields(localId, text, date, SyncStatus.PENDING)
        enqueue(
            OutboxMutationEntity.TYPE_UPDATE_ASSET_COMMENT,
            json.encodeToString(OutboxAssetCommentUpdatePayload(localCommentId = localId, text = text, date = date)),
        )
        syncSoon()
    }

    suspend fun deleteComment(localId: Long) {
        val current = commentDao.getById(localId) ?: return
        current.outboxId?.let { outboxDao.delete(it) }
        commentDao.delete(localId)
        val serverId = current.serverId ?: return
        enqueue(
            OutboxMutationEntity.TYPE_DELETE_ASSET_COMMENT,
            json.encodeToString(OutboxAssetCommentDeletePayload(parentKind = current.parentKind, serverId = serverId)),
        )
        syncSoon()
    }

    /** Pulls sets, then items (each with its comments), via one delta request each. */
    suspend fun refreshFromBackend(): PullOutcome {
        syncManager.syncNow()
        val sets = pullCatching("AssetRepository") {
            cursorStore.pullDelta(
                domain = SET_CURSOR_KEY,
                hasLocalData = { setDao.count() > 0 },
                fetch = { since -> api.getAssetSetsDelta(since) },
                applyFull = { dtos ->
                    setDao.upsertFromServer(dtos.map { it.toEntity() })
                    dtos.forEach { applyComments(AssetCommentEntity.KIND_SET, it.id, it.comments) }
                },
                applyDelta = { dtos, deletedIds ->
                    dtos.forEach {
                        setDao.upsertOne(it.toEntity())
                        applyComments(AssetCommentEntity.KIND_SET, it.id, it.comments)
                    }
                    deletedIds.forEach { deleteSyncedSetFromServer(it) }
                },
            )
        }
        val items = pullCatching("AssetRepository") {
            cursorStore.pullDelta(
                domain = ITEM_CURSOR_KEY,
                hasLocalData = { itemDao.count() > 0 },
                fetch = { since -> api.getAssetItemsDelta(since) },
                applyFull = { dtos ->
                    itemDao.upsertFromServer(dtos.map { it.toEntity() })
                    dtos.forEach { applyComments(AssetCommentEntity.KIND_ITEM, it.id, it.comments) }
                },
                applyDelta = { dtos, deletedIds ->
                    dtos.forEach {
                        itemDao.upsertOne(it.toEntity())
                        applyComments(AssetCommentEntity.KIND_ITEM, it.id, it.comments)
                    }
                    deletedIds.forEach { deleteSyncedItemFromServer(it) }
                },
            )
        }
        return sets + items
    }

    private suspend fun applyComments(kind: String, parentId: String, comments: List<AssetCommentDto>) {
        commentDao.upsertFromServer(
            kind, parentId,
            comments.map {
                AssetCommentEntity(serverId = it.id, parentKind = kind, parentId = parentId, text = it.text, date = it.date, syncStatus = SyncStatus.SYNCED)
            },
        )
    }

    // Delta-pull deletes; rows with a pending local change are left alone.
    private suspend fun deleteSyncedItemFromServer(serverId: String) {
        val item = itemDao.findLocalIdByServerId(serverId)?.let { itemDao.getById(it) } ?: return
        if (item.syncStatus == SyncStatus.SYNCED) removeItemLocally(item)
    }

    private suspend fun deleteSyncedSetFromServer(serverId: String) {
        val set = setDao.findLocalIdByServerId(serverId)?.let { setDao.getById(it) } ?: return
        if (set.syncStatus != SyncStatus.SYNCED) return
        commentDao.deleteByParent(AssetCommentEntity.KIND_SET, serverId)
        setDao.delete(set.id)
    }

    private companion object {
        const val ITEM_CURSOR_KEY = "AssetItem"
        const val SET_CURSOR_KEY = "AssetSet"
        val STATUS_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }

    /** Applies the fields to [base]; a changed status gets the current time as its status date. */
    private fun AssetItemFields.toEntity(base: AssetItemEntity): AssetItemEntity {
        val statusDate = if (base.statusDate.isEmpty() || base.status != status) {
            LocalDateTime.now().format(STATUS_DATE_FORMAT)
        } else {
            base.statusDate
        }
        return base.copy(
            setId = setId, brand = brand, model = model, description = description, price = price.ifBlank { null },
            purchaseDate = purchaseDate.ifBlank { null }, dealer = dealer, category = category, location = location,
            status = status, statusDate = statusDate, tags = tags,
        )
    }
}

private fun AssetItemDto.toEntity() = AssetItemEntity(
    serverId = id, setId = setId, brand = brand, model = model, description = description, price = price,
    purchaseDate = purchaseDate, dealer = dealer, category = assetCategoryFromRaw(category), location = location,
    status = status, statusDate = statusDate, tags = tags.map { it.name }, syncStatus = SyncStatus.SYNCED,
)

private fun AssetSetDto.toEntity() = AssetSetEntity(serverId = id, name = name, description = description, syncStatus = SyncStatus.SYNCED)
