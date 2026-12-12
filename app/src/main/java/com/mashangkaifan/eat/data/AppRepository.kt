package com.mashangkaifan.eat.data

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.SyncOperationEntity
import com.mashangkaifan.eat.data.local.toCartItem
import com.mashangkaifan.eat.data.local.toEntity
import com.mashangkaifan.eat.data.local.toFoodPost
import com.mashangkaifan.eat.data.local.toFridgeItem
import com.mashangkaifan.eat.data.local.toItemEntities
import com.mashangkaifan.eat.data.local.toMealPlanEntry
import com.mashangkaifan.eat.data.local.toMessageItem
import com.mashangkaifan.eat.data.local.toOrder
import com.mashangkaifan.eat.data.local.toRecipe
import com.mashangkaifan.eat.data.orders.ApiBatchItemWrite
import com.mashangkaifan.eat.data.orders.ApiBatchWrite
import com.mashangkaifan.eat.data.orders.ApiCancellationWrite
import com.mashangkaifan.eat.data.orders.ApiCategoryDirection
import com.mashangkaifan.eat.data.orders.ApiCategoryWrite
import com.mashangkaifan.eat.data.orders.ApiOrder
import com.mashangkaifan.eat.data.orders.ApiStatusWrite
import com.mashangkaifan.eat.data.orders.KitchenApi
import com.mashangkaifan.eat.data.orders.OrderLocalStore
import com.mashangkaifan.eat.data.orders.OrderSyncProcessor
import com.mashangkaifan.eat.data.orders.OrderSyncScheduler
import com.mashangkaifan.eat.data.orders.toDomainBatches
import com.mashangkaifan.eat.data.orders.toDomainRecipe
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
)

private data class TransientState(
    val selectedDate: String = "2026-12-11",
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val snackbarMessage: String? = null,
    val canManageKitchen: Boolean = false,
    val categories: List<KitchenCategory> = emptyList(),
)

private data class ScopedSnapshot(
    val scope: AccountScope,
    val snapshot: PersistedSnapshot,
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
    private val scopeFlow = combine(sessionStore.session, preferences.currentKitchenId) { session, kitchenId ->
        if (session == null) {
            LegacyDemoScope
        } else {
            AccountScope(session.userId, kitchenId.ifBlank { session.defaultKitchenId })
        }
    }

    suspend fun initialize() {
        seeder.seedIfNeeded()
        seeded.value = true
    }

    fun state(scope: CoroutineScope): StateFlow<AppUiState> {
        exposedState?.let { return it }
        val business = createBusinessFlow()
        val result = combine(business, preferences.themeColor, transient, seeded) { scoped, theme, ui, isSeeded ->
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
                categories = ui.categories,
                pendingSyncCount = snapshot.pendingSyncCount,
            )
        }.stateIn(scope, SharingStarted.Eagerly, AppUiState(isLoading = true))
        exposedState = result
        scope.launch { initialize() }
        return result
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun createBusinessFlow(): Flow<ScopedSnapshot> = scopeFlow.flatMapLatest { scope ->
        val ownerId = scope.ownerId
        val kitchenId = scope.kitchenId
        val first = combine(
            database.recipeDao().observeRecipesWithDetails(ownerId, kitchenId),
            database.orderDao().observeCart(ownerId, kitchenId),
            database.orderDao().observeOrdersWithItems(ownerId, kitchenId),
            database.mealPlanDao().observePlans(ownerId, kitchenId),
            database.fridgeDao().observeItems(ownerId, kitchenId),
        ) { recipes, cart, orders, plans, fridge ->
            PersistedSnapshot(
                recipes = recipes.map { it.toRecipe() },
                cart = cart.map { it.toCartItem() },
                orders = orders.map { it.toOrder() },
                plans = plans.map { it.toMealPlanEntry() },
                fridge = fridge.map { it.toFridgeItem() },
            )
        }
        val second = combine(
            database.messageDao().observeMessages(ownerId, kitchenId),
            database.postDao().observePosts(ownerId, kitchenId),
            database.syncOperationDao().observePendingCount(ownerId, kitchenId),
        ) { messages, posts, pending -> Triple(messages, posts, pending) }
        combine(first, second) { snapshot, social ->
            ScopedSnapshot(
                scope,
                snapshot.copy(
                    messages = social.first.map { it.toMessageItem() },
                    posts = social.second.map { it.toFoodPost() },
                    pendingSyncCount = social.third,
                ),
            )
        }
    }

    fun setSearch(query: String) = transient.update { it.copy(searchQuery = query) }
    fun setCategory(category: String) = transient.update { it.copy(selectedCategory = category) }
    fun selectDate(date: String) = transient.update { it.copy(selectedDate = date) }
    fun consumeSnackbar() = transient.update { it.copy(snackbarMessage = null) }

    internal fun showMessage(message: String) = transient.update { it.copy(snackbarMessage = message) }
    internal suspend fun currentScope(): AccountScope = scopeFlow.first()

    suspend fun submitOrder(): Boolean {
        val scope = currentScope()
        val api = kitchenApi
        if (api == null || scope.ownerId == LegacyDemoScope.ownerId) return submitLocalOrder(scope)
        val session = sessionStore.current() ?: return false
        val cart = database.orderDao().observeCart(scope.ownerId, scope.kitchenId).first()
        if (cart.isEmpty()) return false
        val now = System.currentTimeMillis()
        val clientOpId = UUID.randomUUID().toString()
        val operation = SyncOperationEntity(
            clientOpId = clientOpId,
            ownerId = scope.ownerId,
            kitchenId = scope.kitchenId,
            payloadJson = json.encodeToString(
                ApiBatchWrite.serializer(),
                ApiBatchWrite(
                    clientOpId = clientOpId,
                    items = cart.map { ApiBatchItemWrite(it.recipeId, it.quantity, "标准") },
                ),
            ),
            status = "PENDING",
            attempts = 0,
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction { database.syncOperationDao().upsert(operation) }
        syncScheduler?.enqueue(scope)
        showMessage("订单已加入同步队列")
        return true
    }

    suspend fun drainSyncQueue() {
        val scope = currentScope()
        val api = kitchenApi ?: return
        val processor = syncProcessor ?: OrderSyncProcessor(database, sessionStore, api)
        processor.processPending(scope)
    }

    private suspend fun submitLocalOrder(scope: AccountScope): Boolean = database.withTransaction {
        val cart = database.orderDao().observeCart(scope.ownerId, scope.kitchenId).first()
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
        database.messageDao().upsertMessage(
            MessageItem(
                id = "msg-${UUID.randomUUID()}",
                title = "订单已提交",
                body = "${order.id} 已发给厨房，等待接单。",
                time = "现在",
                unread = true,
                kind = "订单",
            ).toEntity(scope.ownerId, scope.kitchenId),
        )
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
            recipes.items.forEach { remote ->
                val recipe = remote.toDomainRecipe()
                database.recipeDao().upsertRecipe(recipe.toEntity(scope.ownerId, scope.kitchenId), emptyList(), emptyList())
            }
            orderStore.replaceOrders(scope, orders.items)
        }
        val canManage = members.items.any { it.userId == scope.ownerId && (it.role == "OWNER" || it.role == "ADMIN") }
        transient.update {
            it.copy(
                canManageKitchen = canManage,
                categories = categories.items.map { category -> KitchenCategory(category.id, category.name, category.position) },
            )
        }
    }

    internal suspend fun refreshOrders() {
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        val orders = api.orders(session.token, scope.kitchenId)
        database.withTransaction { orderStore.replaceOrders(scope, orders.items) }
    }

    suspend fun refreshCategories() {
        val api = kitchenApi ?: return
        val scope = currentScope()
        val session = sessionStore.current() ?: return
        val categories = api.categories(session.token, scope.kitchenId)
        transient.update {
            it.copy(categories = categories.items.map { category -> KitchenCategory(category.id, category.name, category.position) })
        }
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

    suspend fun updateOrderStatus(orderId: String, status: String) {
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val response = api.updateOrderStatus(session.token, orderId, ApiStatusWrite(status))
        database.withTransaction { orderStore.replaceOrder(currentScope(), response) }
        showMessage("订单状态已更新")
    }

    suspend fun toggleOrderItemCancelled(itemId: String) {
        val api = kitchenApi ?: return
        val session = sessionStore.current() ?: return
        val current = exposedState?.value?.orders?.flatMap { it.items }?.firstOrNull { it.id == itemId }
        val response = api.cancelItem(
            session.token,
            itemId,
            ApiCancellationWrite(cancelled = current?.status != "CANCELLED"),
        )
        database.withTransaction { orderStore.replaceOrder(currentScope(), response) }
        showMessage("订单明细已更新")
    }

    suspend fun repeatOrder(orderId: String) {
        val scope = currentScope()
        val order = database.orderDao().observeOrdersWithItems(scope.ownerId, scope.kitchenId).first()
            .firstOrNull { it.order.id == orderId } ?: return
        order.items.forEach { item ->
            val existing = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, item.recipeId)
            database.orderDao().upsertCartItem(
                CartItemEntity(
                    ownerId = scope.ownerId,
                    kitchenId = scope.kitchenId,
                    recipeId = item.recipeId,
                    quantity = (existing?.quantity ?: 0) + item.quantity,
                ),
            )
        }
        showMessage("已按原批次加入菜篮")
    }

    fun randomRecipe(): Recipe? {
        val recipe = exposedState?.value?.recipes?.randomOrNull()
        if (recipe != null) showMessage("今天就吃：${recipe.title}")
        return recipe
    }
}
