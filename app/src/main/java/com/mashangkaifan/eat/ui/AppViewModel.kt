package com.mashangkaifan.eat.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mashangkaifan.eat.data.AppRepository
import com.mashangkaifan.eat.data.addToCart
import com.mashangkaifan.eat.data.updateCart
import com.mashangkaifan.eat.data.removeCartItem
import com.mashangkaifan.eat.data.clearCart
import com.mashangkaifan.eat.data.addMeal
import com.mashangkaifan.eat.data.removeMeal
import com.mashangkaifan.eat.data.addRecipe
import com.mashangkaifan.eat.data.addFridgeItem
import com.mashangkaifan.eat.data.toggleFridgeConsumed
import com.mashangkaifan.eat.data.markMessageRead
import com.mashangkaifan.eat.data.markAllMessagesRead
import com.mashangkaifan.eat.data.setThemeColor
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.data.social.Gathering
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

interface AppActions {
    fun setSearch(query: String)
    fun setCategory(category: String)
    fun selectDate(date: String)
    fun setThemeColor(color: Long)
    fun consumeSnackbar()
    fun addToCart(recipeId: String)
    fun updateCart(recipeId: String, delta: Int)
    fun removeCartItem(recipeId: String)
    fun clearCart()
    suspend fun submitOrder(): Boolean
    fun retryFailedSync()
    fun refreshKitchen()
    fun refreshCurrentSource()
    fun enterGathering(gathering: Gathering)
    fun leaveGathering()
    fun updateOrderStatus(orderId: String, status: String)
    fun bulkUpdateOrders(orderIds: List<String>, status: String)
    fun toggleOrderItemCancelled(itemId: String)
    fun updateOrderItemQuantity(itemId: String, quantity: Int)
    fun deleteOrderItem(itemId: String)
    fun createCategory(name: String)
    fun renameCategory(categoryId: String, name: String)
    fun moveCategory(categoryId: String, direction: String)
    fun deleteCategory(categoryId: String)
    fun repeatOrder(orderId: String)
    fun addMeal(date: String, slot: String, recipeId: String)
    fun removeMeal(date: String, slot: String)
    suspend fun addRecipe(name: String, description: String, category: String, minutes: Int, difficulty: String, ingredients: List<String> = listOf("食材待补充"), steps: List<String> = listOf("步骤待补充")): String?
    suspend fun saveRecipe(recipeId: String?, recipe: Recipe): String?
    fun moveRecipe(recipeId: String, direction: String)
    fun bulkRecipes(recipeIds: List<String>, status: String)
    suspend fun addFridgeItem(name: String, amount: String): Boolean
    fun toggleFridgeConsumed(id: String)
    fun markMessageRead(id: String)
    fun markAllMessagesRead()
    fun randomRecipe(): Recipe?
}

@HiltViewModel
class AppViewModel @Inject constructor(
    private val repository: AppRepository,
) : ViewModel(), AppActions {
    val state = repository.state(viewModelScope)

    override fun setSearch(query: String) = repository.setSearch(query)
    override fun setCategory(category: String) = repository.setCategory(category)
    override fun selectDate(date: String) = repository.selectDate(date)
    override fun consumeSnackbar() = repository.consumeSnackbar()
    override fun randomRecipe(): Recipe? = repository.randomRecipe()

    override fun setThemeColor(color: Long) {
        viewModelScope.launch { repository.setThemeColor(color) }
    }
    override fun addToCart(recipeId: String) {
        viewModelScope.launch { repository.addToCart(recipeId) }
    }
    override fun updateCart(recipeId: String, delta: Int) {
        viewModelScope.launch { repository.updateCart(recipeId, delta) }
    }
    override fun removeCartItem(recipeId: String) {
        viewModelScope.launch { repository.removeCartItem(recipeId) }
    }
    override fun clearCart() {
        viewModelScope.launch { repository.clearCart() }
    }
    override suspend fun submitOrder(): Boolean = try {
        repository.submitOrder()
    } catch (error: Exception) {
        repository.showMessage(error.message ?: "订单提交失败，请稍后重试")
        false
    }
    override fun retryFailedSync() {
        viewModelScope.launch { repository.retryFailedSync() }
    }
    override fun enterGathering(gathering: Gathering) { viewModelScope.launch { repository.enterGathering(gathering) } }
    override fun leaveGathering() = repository.leaveGathering()
    override fun refreshCurrentSource() {
        viewModelScope.launch {
            try { repository.refreshCurrentSource() } catch (error: Exception) { repository.showMessage(error.message ?: "数据刷新失败，请稍后重试") }
        }
    }
    override fun refreshKitchen() {
        viewModelScope.launch {
            try {
                repository.refreshKitchen()
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "厨房数据刷新失败，请稍后重试")
            }
        }
    }
    override fun updateOrderStatus(orderId: String, status: String) {
        viewModelScope.launch {
            try {
                repository.updateOrderStatus(orderId, status)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "订单状态更新失败")
            }
        }
    }
    override fun bulkUpdateOrders(orderIds: List<String>, status: String) {
        viewModelScope.launch {
            try {
                repository.bulkUpdateOrders(orderIds, status)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "订单批量操作失败")
            }
        }
    }
    override fun toggleOrderItemCancelled(itemId: String) {
        viewModelScope.launch {
            try {
                repository.toggleOrderItemCancelled(itemId)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "订单明细更新失败")
            }
        }
    }
    override fun updateOrderItemQuantity(itemId: String, quantity: Int) {
        viewModelScope.launch {
            try {
                repository.updateOrderItemQuantity(itemId, quantity)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "明细数量更新失败")
            }
        }
    }
    override fun deleteOrderItem(itemId: String) {
        viewModelScope.launch {
            try {
                repository.deleteOrderItem(itemId)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "订单明细删除失败")
            }
        }
    }
    override fun createCategory(name: String) {
        viewModelScope.launch {
            try {
                repository.createCategory(name)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "分类创建失败")
            }
        }
    }
    override fun renameCategory(categoryId: String, name: String) {
        viewModelScope.launch {
            try {
                repository.renameCategory(categoryId, name)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "分类重命名失败")
            }
        }
    }
    override fun moveCategory(categoryId: String, direction: String) {
        viewModelScope.launch {
            try {
                repository.moveCategory(categoryId, direction)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "分类顺序更新失败")
            }
        }
    }
    override fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            try {
                repository.deleteCategory(categoryId)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "分类删除失败")
            }
        }
    }
    override fun repeatOrder(orderId: String) {
        viewModelScope.launch { repository.repeatOrder(orderId) }
    }
    override fun addMeal(date: String, slot: String, recipeId: String) {
        viewModelScope.launch { repository.addMeal(date, slot, recipeId) }
    }
    override fun removeMeal(date: String, slot: String) {
        viewModelScope.launch { repository.removeMeal(date, slot) }
    }
    override suspend fun addRecipe(name: String, description: String, category: String, minutes: Int, difficulty: String, ingredients: List<String>, steps: List<String>): String? = try {
        repository.addRecipe(name, description, category, minutes, difficulty, ingredients, steps)
    } catch (error: Exception) {
        repository.showMessage(error.message ?: "菜谱保存失败，请稍后重试")
        null
    }
    override suspend fun saveRecipe(recipeId: String?, recipe: Recipe): String? = try {
        repository.saveRecipe(recipeId, recipe)
    } catch (error: Exception) {
        repository.showMessage(error.message ?: "菜谱保存失败，请稍后重试")
        null
    }
    override fun moveRecipe(recipeId: String, direction: String) {
        viewModelScope.launch {
            try {
                repository.moveRecipe(recipeId, direction)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "菜谱排序失败")
            }
        }
    }
    override fun bulkRecipes(recipeIds: List<String>, status: String) {
        viewModelScope.launch {
            try {
                repository.bulkRecipes(recipeIds, status)
            } catch (error: Exception) {
                repository.showMessage(error.message ?: "菜谱批量操作失败")
            }
        }
    }
    override suspend fun addFridgeItem(name: String, amount: String): Boolean = repository.addFridgeItem(name, amount)
    override fun toggleFridgeConsumed(id: String) {
        viewModelScope.launch { repository.toggleFridgeConsumed(id) }
    }
    override fun markMessageRead(id: String) {
        viewModelScope.launch { repository.markMessageRead(id) }
    }
    override fun markAllMessagesRead() {
        viewModelScope.launch { repository.markAllMessagesRead() }
    }
}
