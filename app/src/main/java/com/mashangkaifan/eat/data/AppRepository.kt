package com.mashangkaifan.eat.data

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.toCartItem
import com.mashangkaifan.eat.data.local.toEntity
import com.mashangkaifan.eat.data.local.toFoodPost
import com.mashangkaifan.eat.data.local.toFridgeItem
import com.mashangkaifan.eat.data.local.toItemEntities
import com.mashangkaifan.eat.data.local.toMealPlanEntry
import com.mashangkaifan.eat.data.local.toMessageItem
import com.mashangkaifan.eat.data.local.toOrder
import com.mashangkaifan.eat.data.local.toRecipe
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

private data class PersistedSnapshot(
    val recipes: List<Recipe> = emptyList(),
    val cart: List<CartItem> = emptyList(),
    val orders: List<Order> = emptyList(),
    val plans: List<MealPlanEntry> = emptyList(),
    val fridge: List<FridgeItem> = emptyList(),
    val messages: List<MessageItem> = emptyList(),
    val posts: List<FoodPost> = emptyList(),
)

private data class TransientState(
    val selectedDate: String = "2026-12-11",
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val snackbarMessage: String? = null,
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
) {
    private val transient = MutableStateFlow(TransientState())
    private val seeded = MutableStateFlow(false)
    private var exposedState: StateFlow<AppUiState>? = null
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
        ) { messages, posts -> messages to posts }
        combine(first, second) { snapshot, social ->
            ScopedSnapshot(
                scope,
                snapshot.copy(
                    messages = social.first.map { it.toMessageItem() },
                    posts = social.second.map { it.toFoodPost() },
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

    suspend fun submitOrder(): Boolean = database.withTransaction {
        val scope = currentScope()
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
        showMessage("已按原订单加入菜篮")
    }

    fun randomRecipe(): Recipe? {
        val recipe = exposedState?.value?.recipes?.randomOrNull()
        if (recipe != null) showMessage("今天就吃：${recipe.title}")
        return recipe
    }
}
