package com.mashangkaifan.eat.data

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.FoodPostEntity
import com.mashangkaifan.eat.data.local.MessageEntity
import com.mashangkaifan.eat.data.local.SyncOperationEntity
import com.mashangkaifan.eat.data.local.toCartItem
import com.mashangkaifan.eat.data.local.toEntity
import com.mashangkaifan.eat.data.local.toFoodPost
import com.mashangkaifan.eat.data.local.toFridgeItem
import com.mashangkaifan.eat.data.local.toIngredientEntities
import com.mashangkaifan.eat.data.local.toItemEntities
import com.mashangkaifan.eat.data.local.toMealPlanEntry
import com.mashangkaifan.eat.data.local.toMessageItem
import com.mashangkaifan.eat.data.local.toOrder
import com.mashangkaifan.eat.data.local.toRecipe
import com.mashangkaifan.eat.data.local.toStepEntities
import com.mashangkaifan.eat.data.orders.ApiBatchItemWrite
import com.mashangkaifan.eat.data.orders.ApiBatchWrite
import com.mashangkaifan.eat.data.orders.ApiCancellationWrite
import com.mashangkaifan.eat.data.orders.ApiCategoryDirection
import com.mashangkaifan.eat.data.orders.ApiCategoryWrite
import com.mashangkaifan.eat.data.orders.ApiOrderBulkWrite
import com.mashangkaifan.eat.data.orders.ApiQuantityWrite
import com.mashangkaifan.eat.data.orders.ApiRecipeBulkWrite
import com.mashangkaifan.eat.data.orders.ApiStatusWrite
import com.mashangkaifan.eat.data.orders.KitchenApi
import com.mashangkaifan.eat.data.orders.OrderLocalStore
import com.mashangkaifan.eat.data.orders.OrderSyncProcessor
import com.mashangkaifan.eat.data.orders.OrderSyncScheduler
import com.mashangkaifan.eat.data.orders.toApiWrite
import com.mashangkaifan.eat.data.orders.toDomainRecipe
import com.mashangkaifan.eat.data.social.Gathering
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private data class PersistedSnapshot(
    val recipes: List<Recipe> = emptyList(),
    val cart: List<CartItem> = emptyList(),
    val orders: List<Order> = emptyList(),
    val plans: List<MealPlanEntry> = emptyList(),
    val fridge: List<FridgeItem> = emptyList(),
    val messages: List<MessageItem> = emptyList(),
    val posts: List<FoodPost> = emptyList(),
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
)

private data class TransientState(
    val selectedDate: String = "2026-12-11",
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val snackbarMessage: String? = null,
    val canManageKitchen: Boolean = false,
    val canManageOrders: Boolean = false,
    val isSourceReadOnly: Boolean = false,
    val categories: List<KitchenCategory> = emptyList(),
)

private data class GatheringSelection(val cacheOwnerId: String, val gathering: Gathering)

private data class ScopedSnapshot(val scope: AccountScope, val snapshot: PersistedSnapshot)

private data class SocialSnapshot(
    val messages: List<MessageEntity>,
    val posts: List<FoodPostEntity>,
    val pending: Int,
    val failed: Int,
)

@Singleton
class AppRepository @Inject constructor(
    internal val database: EatDatabase,
    private val seeder: DatabaseSeeder,
    internal val preferences: UserPreferencesRepository,
    internal val sessionStore: SessionStore,
    internal val kitchenApi: KitchenApi? = null,
    private val syncScheduler: OrderSyncScheduler? = null,
    private val syncProcessor: OrderSyncProcessor? = null,
) {
    private val transient = MutableStateFlow(TransientState())
    private val seeded = MutableStateFlow(false)
    private var exposedState: StateFlow<AppUiState>? = null
    private val orderStore = OrderLocalStore(database)
    private val json = Json { ignoreUnknownKeys = true }
    private val activeGathering = MutableStateFlow<GatheringSelection?>(null)
    private val scopeFlow = combine(sessionStore.session, preferences.currentKitchenId, activeGathering) { session, kitchenId, selection ->
        if (session == null) LegacyDemoScope
        else if (selection != null && selection.cacheOwnerId == session.userId) AccountScope(session.userId, selection.gathering.kitchenId, selection.gathering.id)
        else AccountScope(session.userId, kitchenId.ifBlank { session.defaultKitchenId })
    }

    suspend fun initialize() {
        seeder.seedIfNeeded()
        seeded.value = true
    }

    fun state(scope: CoroutineScope): StateFlow<AppUiState> {
        exposedState?.let { return it }
        val result = combine(createBusinessFlow(), preferences.themeColor, transient, seeded) { scoped, theme, ui, isSeeded ->
            val snapshot = scoped.snapshot
            AppUiState(
                ownerId = scoped.scope.ownerId,
                kitchenId = scoped.scope.kitchenId,
                recipes = snapshot.recipes,
                cart = snapshot.cart,
                orders = snapshot.orders,
                plans = snapshot.plans,
                fridge = snapshot.fridge,
                messages = snapshot.messages,
                posts = snapshot.posts,
                selectedDate = ui.selectedDate,
                selectedCategory = ui.selectedCategory,
                searchQuery = ui.searchQuery,
                themeColor = theme,
                snackbarMessage = ui.snackbarMessage,
                isLoading = !isSeeded,
                canManageKitchen = ui.canManageKitchen,
                canManageOrders = ui.canManageOrders,
                isSourceReadOnly = ui.isSourceReadOnly,
                categories = ui.categories,
                pendingSyncCount = snapshot.pendingSyncCount,
                failedSyncCount = snapshot.failedSyncCount,
                gatheringId = scoped.scope.gatheringId,
                activeGatheringTitle = if (scoped.scope.gatheringId.isBlank()) "" else activeGathering.value?.gathering?.title.orEmpty(),
            )
        }.stateIn(scope, SharingStarted.Eagerly, AppUiState(isLoading = true))
        exposedState = result
        scope.launch { initialize() }
        scope.launch {
            sessionStore.session.collect { session ->
                if (session?.userId != activeGathering.value?.cacheOwnerId) activeGathering.value = null
            }
        }
        return result
    }

    private fun observeRecipes(scope: AccountScope): Flow<List<Recipe>> =
        if (scope.gatheringId.isBlank()) database.recipeDao().observeRecipesWithDetails(scope.ownerId, scope.kitchenId)
            .map { details -> details.map { it.toRecipe() } }
        else database.socialDao().observeGatheringRecipes(scope.ownerId, scope.gatheringId)
            .map { entities -> entities.mapNotNull { entity ->
                runCatching { json.decodeFromString(com.mashangkaifan.eat.data.orders.ApiRecipe.serializer(), entity.payloadJson).toDomainRecipe() }.getOrNull()
            } }

    internal suspend fun currentRecipes(scope: AccountScope): List<Recipe> = observeRecipes(scope).first()
    internal fun readOnly(scope: AccountScope): Boolean = scope.gatheringId.isNotBlank() && activeGathering.value?.gathering?.status == "ENDED"

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun createBusinessFlow(): Flow<ScopedSnapshot> = scopeFlow.flatMapLatest { scope ->
        val ownerId = scope.ownerId
        val kitchenId = scope.kitchenId
        val first = combine(
            observeRecipes(scope),
            database.orderDao().observeCart(ownerId, kitchenId, scope.gatheringId),
            database.orderDao().observeOrdersWithItems(ownerId, kitchenId, scope.gatheringId),
            database.mealPlanDao().observePlans(ownerId, kitchenId),
            database.fridgeDao().observeItems(ownerId, kitchenId),
        ) { recipes, cart, orders, plans, fridge ->
            PersistedSnapshot(
                recipes = recipes,
                cart = cart.map { it.toCartItem() },
                orders = orders.map { it.toOrder() },
                plans = plans.map { it.toMealPlanEntry() },
                fridge = fridge.map { it.toFridgeItem() },
            )
        }
        val second = combine(
            database.messageDao().observeMessages(ownerId, kitchenId),
            database.postDao().observePosts(ownerId, kitchenId),
            database.syncOperationDao().observePendingCount(ownerId, kitchenId, scope.gatheringId),
            database.syncOperationDao().observeFailedCount(ownerId, kitchenId, scope.gatheringId),
        ) { messages, posts, pending, failed -> SocialSnapshot(messages, posts, pending, failed) }
        combine(first, second) { snapshot, social ->
            ScopedSnapshot(scope, snapshot.copy(
                messages = social.messages.map { it.toMessageItem() },
                posts = social.posts.map { it.toFoodPost() },
                pendingSyncCount = social.pending,
                failedSyncCount = social.failed,
            ))
        }
    }

    fun setSearch(query: String) = transient.update { it.copy(searchQuery = query) }
    fun setCategory(category: String) = transient.update { it.copy(selectedCategory = category) }
    fun selectDate(date: String) = transient.update { it.copy(selectedDate = date) }
    fun consumeSnackbar() = transient.update { it.copy(snackbarMessage = null) }
    internal fun showMessage(message: String) = transient.update { it.copy(snackbarMessage = message) }
    internal suspend fun currentScope(): AccountScope = scopeFlow.first()

    internal suspend fun isRequiredForMember(recipeId: String): Boolean {
        if (transient.value.canManageOrders) return false
        val scope = currentScope()
        return currentRecipes(scope).firstOrNull { it.id == recipeId }?.mustOrder == true
    }

    internal suspend fun requiredRecipeIdsForMember(): Set<String> {
        if (transient.value.canManageOrders) return emptySet()
        val scope = currentScope()
        return currentRecipes(scope).filter { it.mustOrder && it.status == "PUBLISHED" }.map { it.id }.toSet()
    }

    suspend fun enterGathering(gathering: Gathering) {
        val current = currentScope()
        if (current.ownerId != LegacyDemoScope.ownerId) activeGathering.value = GatheringSelection(current.ownerId, gathering)
    }
    fun leaveGathering() { activeGathering.value = null }

    suspend fun submitOrder(): Boolean {
        val scope = currentScope()
        if (readOnly(scope)) { showMessage("聚会已结束，历史订单只读"); return false }
        if (kitchenApi == null || scope.ownerId == LegacyDemoScope.ownerId) return submitLocalOrder(scope)
        sessionStore.current() ?: return false
        if (database.syncOperationDao().nextPending(scope.ownerId, scope.kitchenId, scope.gatheringId) != null) {
            showMessage("已有待同步批次，请同步后再提交")
            return false
        }
        if (database.syncOperationDao().nextFailed(scope.ownerId, scope.kitchenId, scope.gatheringId) != null) {
            showMessage("请先重试同步失败的批次")
            return false
        }
        val cart = database.orderDao().observeCart(scope.ownerId, scope.kitchenId, scope.gatheringId).first()
        if (cart.isEmpty()) return false
        val now = System.currentTimeMillis()
        val clientOpId = UUID.randomUUID().toString()
        val operation = SyncOperationEntity(
            clientOpId = clientOpId,
            ownerId = scope.ownerId,
            kitchenId = scope.kitchenId,
            payloadJson = json.encodeToString(ApiBatchWrite.serializer(), ApiBatchWrite(
                clientOpId = clientOpId,
                items = cart.map { ApiBatchItemWrite(it.recipeId, it.quantity, "标准") },
            )),
            status = "PENDING",
            attempts = 0,
            createdAt = now,
            updatedAt = now,
            gatheringId = scope.gatheringId,
        )
        database.withTransaction { database.syncOperationDao().upsert(operation) }
        syncScheduler?.enqueue(scope)
        showMessage("订单已加入同步队列")
        return true
    }

    suspend fun retryFailedSync(): Boolean {
        val scope = currentScope()
        val count = database.syncOperationDao().requeueFailed(scope.ownerId, scope.kitchenId, System.currentTimeMillis(), scope.gatheringId)
        if (count == 0) return false
        syncScheduler?.enqueue(scope)
        showMessage("失败批次已重新加入同步队列")
        return true
    }

    suspend fun drainSyncQueue() {
        val scope = currentScope()
        val api = kitchenApi ?: return
        val processor = syncProcessor ?: OrderSyncProcessor(database, sessionStore, api)
        processor.processPending(scope)
    }

    private suspend fun submitLocalOrder(scope: AccountScope): Boolean = database.withTransaction {
        val cart = database.orderDao().observeCart(scope.ownerId, scope.kitchenId, scope.gatheringId).first()
        if (cart.isEmpty()) return@withTransaction false
        val recipes = database.recipeDao().observeRecipesWithDetails(scope.ownerId, scope.kitchenId).first().map { it.toRecipe() }
        val nextNumber = 1001 + database.orderDao().countOrders(scope.ownerId, scope.kitchenId)
        val order = Order(
            id = "ORD-$nextNumber",
            items = cart.map { it.toCartItem() },
            createdAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("M月d日 HH:mm")),
            status = "待接单",
        )
        database.orderDao().insertOrder(order.toEntity(scope.ownerId, scope.kitchenId, UUID.randomUUID().toString()))
        database.orderDao().insertOrderItems(order.toItemEntities(recipes))
        database.messageDao().upsertMessage(MessageItem(
            id = "msg-${UUID.randomUUID()}",
            title = "订单已提交",
            body = "${order.id} 已发给厨房，等待接单。",
            time = "现在",
            unread = true,
            kind = "订单",
        ).toEntity(scope.ownerId, scope.kitchenId))
        database.orderDao().clearCart(scope.ownerId, scope.kitchenId)
        showMessage("订单已提交给厨房")
        true
    }

    suspend fun refreshKitchen() {
        val api = kitchenApi ?: return
        val scope = currentScope()
        if (scope.ownerId == LegacyDemoScope.ownerId) return
        val session = sessionStore.current() ?: return
        val recipes = api.recipes(session.token, scope.kitchenId)
        val orders = api.orders(session.token, scope.kitchenId)
        val members = api.members(session.token, scope.kitchenId)
        val categories = api.categories(session.token, scope.kitchenId)
        database.withTransaction {
            database.recipeDao().markAllRecipesDeleted(scope.ownerId, scope.kitchenId, System.currentTimeMillis())
            recipes.items.forEach { remote ->
                val recipe = remote.toDomainRecipe()
                database.recipeDao().upsertRecipe(
                    recipe.toEntity(scope.ownerId, scope.kitchenId),
                    recipe.toIngredientEntities(),
                    recipe.toStepEntities(),
                )
            }
            ensureRequiredCart(scope, recipes.items.filter { it.mustOrder && it.status == "PUBLISHED" }.map { it.id })
            orderStore.replaceOrders(scope, orders.items)
        }
        val canManage = members.items.any { it.userId == scope.ownerId && (it.role == "OWNER" || it.role == "ADMIN") }
        transient.update {
            it.copy(
                canManageKitchen = canManage,
                canManageOrders = canManage,
                isSourceReadOnly = false,
                categories = categories.items.map { category -> KitchenCategory(category.id, category.name, category.position) },
            )
        }
    }

    suspend fun refreshCurrentSource() {
        val scope = currentScope()
        if (scope.gatheringId.isBlank()) { refreshKitchen(); return }
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val selection = activeGathering.value ?: return
        val recipes = api.gatheringRecipes(session.token, scope.gatheringId)
        val orders = api.gatheringOrders(session.token, scope.gatheringId)
        database.withTransaction {
            database.socialDao().replaceGatheringRecipes(scope.ownerId, scope.gatheringId, recipes.items.map { recipe ->
                com.mashangkaifan.eat.data.local.GatheringRecipeEntity(scope.ownerId, scope.gatheringId, recipe.id,
                    json.encodeToString(com.mashangkaifan.eat.data.orders.ApiRecipe.serializer(), recipe))
            })
            ensureRequiredCart(scope, recipes.items.filter { it.mustOrder && it.status == "PUBLISHED" }.map { it.id })
            orderStore.replaceOrders(scope, orders.items)
        }
        val canManage = selection.gathering.hostId == scope.ownerId
        val categories = recipes.items.map { it.category.ifBlank { "未分类" } }.distinct().mapIndexed { index, name -> KitchenCategory("gathering-$index", name, index) }
        transient.update { it.copy(canManageKitchen=false, canManageOrders=canManage,
            isSourceReadOnly=selection.gathering.status == "ENDED", categories=categories) }
    }

    private suspend fun ensureRequiredCart(scope: AccountScope, recipeIds: List<String>) {
        recipeIds.forEach { recipeId ->
            if (database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, recipeId, scope.gatheringId) == null) {
                database.orderDao().upsertCartItem(CartItemEntity(scope.ownerId, scope.kitchenId, recipeId, 1, scope.gatheringId))
            }
        }
    }

    internal suspend fun refreshOrders() {
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        val orders = if (scope.gatheringId.isBlank()) api.orders(session.token, scope.kitchenId) else api.gatheringOrders(session.token, scope.gatheringId)
        database.withTransaction { orderStore.replaceOrders(scope, orders.items) }
    }

    suspend fun refreshCategories() {
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        val categories = api.categories(session.token, scope.kitchenId)
        transient.update { it.copy(categories = categories.items.map { KitchenCategory(it.id, it.name, it.position) }) }
    }

    suspend fun createCategory(name: String) {
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        api.createCategory(session.token, scope.kitchenId, ApiCategoryWrite(name.trim()))
        refreshCategories()
        showMessage("分类已创建")
    }

    suspend fun renameCategory(categoryId: String, name: String) {
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        api.renameCategory(session.token, categoryId, ApiCategoryWrite(name.trim()))
        refreshCategories()
        showMessage("分类已重命名")
    }

    suspend fun moveCategory(categoryId: String, direction: String) {
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        api.moveCategory(session.token, categoryId, ApiCategoryDirection(direction))
        refreshCategories()
        showMessage("分类顺序已更新")
    }

    suspend fun deleteCategory(categoryId: String) {
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        api.deleteCategory(session.token, categoryId)
        refreshCategories()
        showMessage("分类已删除")
    }

    suspend fun saveRecipe(recipeId: String?, recipe: Recipe): String? {
        if (recipe.title.isBlank()) {
            showMessage("请填写菜谱名称")
            return null
        }
        val scope = currentScope()
        val api = kitchenApi
        if (api != null && scope.ownerId != LegacyDemoScope.ownerId) {
            val session = sessionStore.current() ?: return null
            val response = if (recipeId == null) {
                api.createRecipe(session.token, scope.kitchenId, recipe.toApiWrite())
            } else {
                api.updateRecipe(session.token, recipeId, recipe.toApiWrite())
            }
            val saved = response.toDomainRecipe()
            database.recipeDao().upsertRecipe(saved.toEntity(scope.ownerId, scope.kitchenId), saved.toIngredientEntities(), saved.toStepEntities())
            if (saved.mustOrder) ensureRequiredCart(scope, listOf(saved.id))
            showMessage("菜谱已保存到厨房")
            return saved.id
        }
        val id = recipeId ?: "local-${UUID.randomUUID()}"
        val position = if (recipe.position > 0) recipe.position else database.recipeDao().nextRecipePosition(scope.ownerId, scope.kitchenId)
        val saved = recipe.copy(id = id, position = position)
        database.recipeDao().upsertRecipe(saved.toEntity(scope.ownerId, scope.kitchenId), saved.toIngredientEntities(), saved.toStepEntities())
        showMessage("菜谱已保存")
        return id
    }

    suspend fun moveRecipe(recipeId: String, direction: String) {
        val scope = currentScope()
        val api = kitchenApi
        if (api != null && scope.ownerId != LegacyDemoScope.ownerId) {
            val session = sessionStore.current() ?: return
            api.moveRecipe(session.token, recipeId, ApiCategoryDirection(direction))
            refreshKitchen()
            showMessage("菜谱顺序已更新")
            return
        }
        val recipes = database.recipeDao().observeRecipesWithDetails(scope.ownerId, scope.kitchenId).first().map { it.toRecipe() }.toMutableList()
        val index = recipes.indexOfFirst { it.id == recipeId }
        val target = if (direction == "UP") index - 1 else index + 1
        if (index < 0 || target !in recipes.indices) return
        val moved = recipes.removeAt(index)
        recipes.add(target, moved)
        database.withTransaction {
            recipes.forEachIndexed { position, recipe ->
                database.recipeDao().upsertRecipe(recipe.toEntity(scope.ownerId, scope.kitchenId).copy(position = position + 1), recipe.toIngredientEntities(), recipe.toStepEntities())
            }
        }
    }

    suspend fun bulkRecipes(recipeIds: List<String>, status: String) {
        if (recipeIds.isEmpty()) return
        val scope = currentScope()
        val api = kitchenApi
        if (api != null && scope.ownerId != LegacyDemoScope.ownerId) {
            val session = sessionStore.current() ?: return
            api.bulkRecipes(session.token, scope.kitchenId, ApiRecipeBulkWrite(recipeIds, status))
            refreshKitchen()
            showMessage("菜谱批量操作已完成")
            return
        }
        val now = System.currentTimeMillis()
        database.withTransaction {
            recipeIds.forEach { recipeId ->
                val details = database.recipeDao().getRecipeWithDetails(recipeId, scope.ownerId, scope.kitchenId) ?: return@forEach
                val recipe = details.recipe
                database.recipeDao().insertRecipe(if (status == "DELETE") recipe.copy(deletedAt = now) else recipe.copy(status = status))
            }
        }
    }

    suspend fun updateOrderStatus(orderId: String, status: String) {
        val scope = currentScope()
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val response = api.updateOrderStatus(session.token, orderId, ApiStatusWrite(status))
        database.withTransaction { orderStore.replaceOrder(scope, response) }
        showMessage("订单状态已更新")
    }

    suspend fun bulkUpdateOrders(orderIds: List<String>, status: String) {
        if (orderIds.isEmpty()) return
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        val response = if (scope.gatheringId.isBlank()) api.bulkUpdateOrders(session.token, scope.kitchenId, ApiOrderBulkWrite(orderIds, status)) else api.bulkGatheringOrders(session.token, scope.gatheringId, ApiOrderBulkWrite(orderIds, status))
        database.withTransaction { orderStore.replaceOrders(scope, response.items) }
        showMessage("订单批量操作已完成")
    }

    suspend fun toggleOrderItemCancelled(itemId: String) {
        val scope = currentScope()
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val current = exposedState?.value?.orders?.flatMap { it.items }?.firstOrNull { it.id == itemId }
        val response = api.cancelItem(session.token, itemId, ApiCancellationWrite(cancelled = current?.status != "CANCELLED"))
        database.withTransaction { orderStore.replaceOrder(scope, response) }
        showMessage("订单明细已更新")
    }

    suspend fun updateOrderItemQuantity(itemId: String, quantity: Int) {
        if (quantity !in 1..9999) return
        val scope = currentScope()
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val response = api.updateOrderItemQuantity(session.token, itemId, ApiQuantityWrite(quantity))
        database.withTransaction { orderStore.replaceOrder(scope, response) }
        showMessage("明细数量已更新")
    }

    suspend fun deleteOrderItem(itemId: String) {
        val scope = currentScope()
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val response = api.deleteOrderItem(session.token, itemId)
        database.withTransaction { orderStore.replaceOrder(scope, response) }
        showMessage("订单明细已删除")
    }

    suspend fun repeatOrder(orderId: String) {
        val scope = currentScope()
        if (readOnly(scope)) { showMessage("聚会已结束，历史订单只读"); return }
        val order = database.orderDao().observeOrdersWithItems(scope.ownerId, scope.kitchenId, scope.gatheringId).first()
            .firstOrNull { it.order.id == orderId } ?: return
        order.items.forEach { item ->
            val existing = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, item.recipeId, scope.gatheringId)
            database.orderDao().upsertCartItem(CartItemEntity(
                ownerId = scope.ownerId,
                kitchenId = scope.kitchenId,
                recipeId = item.recipeId,
                quantity = (existing?.quantity ?: 0) + item.quantity,
                gatheringId = scope.gatheringId,
            ))
        }
        showMessage("已按原批次加入菜篮")
    }

    fun randomRecipe(): Recipe? {
        val recipe = exposedState?.value?.recipes?.filter { it.status == "PUBLISHED" }?.randomOrNull()
        if (recipe != null) showMessage("今天就吃：${recipe.title}")
        return recipe
    }
}
