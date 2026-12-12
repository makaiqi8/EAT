package com.mashangkaifan.eat.ui

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.feature.cart.CartScreen
import com.mashangkaifan.eat.feature.categories.CategoryScreen
import com.mashangkaifan.eat.feature.discover.DiscoverScreen
import com.mashangkaifan.eat.feature.fridge.FridgeScreen
import com.mashangkaifan.eat.feature.home.HomeScreen
import com.mashangkaifan.eat.feature.contacts.ContactsScreen
import com.mashangkaifan.eat.feature.gathering.GatheringsScreen
import com.mashangkaifan.eat.feature.gathering.GatheringDetailScreen
import com.mashangkaifan.eat.feature.gathering.InviteQrDialog
import com.mashangkaifan.eat.feature.gathering.QrJoinDialog
import com.mashangkaifan.eat.feature.social.SocialActions
import com.mashangkaifan.eat.data.social.SocialUiState
import com.mashangkaifan.eat.feature.orders.OrdersScreen
import com.mashangkaifan.eat.feature.plan.MealPlanScreen
import com.mashangkaifan.eat.feature.profile.ProfileScreen
import com.mashangkaifan.eat.feature.auth.AuthActions
import com.mashangkaifan.eat.feature.auth.AuthUiState
import com.mashangkaifan.eat.feature.recipe.AddRecipeScreen
import com.mashangkaifan.eat.feature.recipe.RecipeDetailScreen
import com.mashangkaifan.eat.feature.recipe.RecipeManagementScreen
import com.mashangkaifan.eat.feature.settings.ThemeScreen
import com.mashangkaifan.eat.ui.components.AppBottomBar
import com.mashangkaifan.eat.ui.components.ErrorState
import com.mashangkaifan.eat.ui.components.JellyBackground
import com.mashangkaifan.eat.ui.components.JellyImage
import com.mashangkaifan.eat.ui.components.bottomItems
import com.mashangkaifan.eat.ui.navigation.AppDestination

@Composable
fun EatApp(state: AppUiState, actions: AppActions, authState: AuthUiState, authActions: AuthActions, socialState: SocialUiState, socialActions: SocialActions) {
    val backStack = rememberNavBackStack(AppDestination.Home)
    val snackbar = remember { SnackbarHostState() }
    var showInviteCode by remember { mutableStateOf<String?>(null) }
    var showQrJoin by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var current by remember { mutableStateOf(backStack.lastOrNull() as? AppDestination ?: AppDestination.Home) }
    val topLevels = remember { bottomItems.map { it.destination } }

    fun goBack() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
            current = backStack.last() as AppDestination
        } else {
            (context as? Activity)?.finish()
        }
    }

    fun selectTop(destination: AppDestination) {
        if (current == destination) return
        current = destination
        backStack[backStack.lastIndex] = destination
    }

    fun navigate(destination: AppDestination) {
        current = destination
        backStack.add(destination)
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let {
            snackbar.showSnackbar(it)
            actions.consumeSnackbar()
        }
    }

    JellyBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!state.isLoading && current in topLevels) AppBottomBar(current, ::selectTop)
            },
        ) { padding ->
            if (state.isLoading) {
                LoadingKitchen(Modifier.fillMaxSize().padding(padding))
            } else {
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.fillMaxSize().padding(padding),
                onBack = { goBack() },
                entryProvider = entryProvider {
                    entry<AppDestination.Home> {
                        HomeScreen(
                            state, actions,
                            onRecipe = { navigate(AppDestination.RecipeDetail(it)) },
                            onAddRecipe = { navigate(AppDestination.AddRecipe) },
                            onPlan = { navigate(AppDestination.MealPlan) },
                            onFridge = { navigate(AppDestination.Fridge) },
                            onCart = { navigate(AppDestination.Cart) },
                            onCategories = { navigate(AppDestination.Categories) },
                            onManageRecipes = { navigate(AppDestination.RecipeManagement) },
                            onRandom = {
                                actions.randomRecipe()?.let { navigate(AppDestination.RecipeDetail(it.id)) }
                            },
                        )
                    }
                    entry<AppDestination.Orders> { OrdersScreen(state, actions, onGoHome = { selectTop(AppDestination.Home) }) }
                    entry<AppDestination.Discover> { DiscoverScreen(state, onRecipe = { navigate(AppDestination.RecipeDetail(it)) }) }
                    entry<AppDestination.Contacts> { ContactsScreen(socialState, socialActions, onGatherings={ navigate(AppDestination.Gatherings) }) }
                    entry<AppDestination.Gatherings> {
                        GatheringsScreen(socialState, socialActions, onBack=::goBack, onGathering={ navigate(AppDestination.GatheringDetail(it)) }, onScanQr={ showQrJoin=true })
                    }
                    entry<AppDestination.GatheringDetail> { key ->
                        val gathering = socialState.gatherings.firstOrNull { it.id == key.gatheringId }
                        if (gathering == null) ErrorState("聚会不存在、已退出或无权查看", ::goBack)
                        else GatheringDetailScreen(gathering, state.ownerId, onBack=::goBack,
                            onEnter={ actions.enterGathering(gathering); selectTop(AppDestination.Home) },
                            onLeave={ socialActions.leave(it); goBack() }, onEnd=socialActions::end, onQr={ showInviteCode=gathering.inviteCode },
                            onUpdate={ title, visibility -> socialActions.updateGathering(gathering.id, title, visibility) })
                    }
                    entry<AppDestination.Profile> {
                        ProfileScreen(
                            authState = authState,
                            authActions = authActions,
                            onPlan = { navigate(AppDestination.MealPlan) },
                            onFridge = { navigate(AppDestination.Fridge) },
                            onTheme = { navigate(AppDestination.ThemeSettings) },
                        )
                    }
                    entry<AppDestination.RecipeDetail> { key ->
                        RecipeDetailScreen(key.recipeId, state, actions, onBack = ::goBack, onEdit = { navigate(AppDestination.EditRecipe(key.recipeId)) })
                    }
                    entry<AppDestination.AddRecipe> {
                        AddRecipeScreen(actions, onBack = ::goBack, state = state, onSaved = { id ->
                            backStack.removeLastOrNull()
                            navigate(AppDestination.RecipeDetail(id))
                        })
                    }
                    entry<AppDestination.EditRecipe> { key ->
                        AddRecipeScreen(actions, onBack = ::goBack, state = state, recipeId = key.recipeId, onSaved = { goBack() })
                    }
                    entry<AppDestination.RecipeManagement> {
                        RecipeManagementScreen(state, actions, onEdit = { navigate(AppDestination.EditRecipe(it)) }, onBack = ::goBack)
                    }
                    entry<AppDestination.Categories> { CategoryScreen(state, actions, onBack = ::goBack) }
                    entry<AppDestination.Cart> {
                        CartScreen(
                            state, actions, onBack = ::goBack,
                            onGoHome = { selectTop(AppDestination.Home) },
                            onOrderComplete = { selectTop(AppDestination.Orders) },
                        )
                    }
                    entry<AppDestination.MealPlan> { MealPlanScreen(state, actions, onBack = ::goBack) }
                    entry<AppDestination.Fridge> { FridgeScreen(state, actions, onBack = ::goBack) }
                    entry<AppDestination.ThemeSettings> { ThemeScreen(state, actions, onBack = ::goBack) }
                },
            )
            }
        }
        showInviteCode?.let { code -> InviteQrDialog(code, onDismiss={ showInviteCode=null }) }
        if (showQrJoin) QrJoinDialog(onCode={ socialActions.join(it); showQrJoin=false }, onDismiss={ showQrJoin=false })
    }
}


@Composable
private fun LoadingKitchen(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            JellyImage(R.drawable.jelly_chef, "正在打开厨房", Modifier.size(96.dp))
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text("正在打开你的厨房…", style = MaterialTheme.typography.titleMedium)
        }
    }
}
