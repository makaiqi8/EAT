package com.mashangkaifan.eat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mashangkaifan.eat.ui.AppViewModel
import com.mashangkaifan.eat.feature.auth.AuthGate
import com.mashangkaifan.eat.feature.auth.AuthViewModel
import com.mashangkaifan.eat.feature.social.SocialViewModel
import com.mashangkaifan.eat.ui.EatApp
import com.mashangkaifan.eat.ui.theme.EatTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AppViewModel = hiltViewModel()
            val authViewModel: AuthViewModel = hiltViewModel()
            val socialViewModel: SocialViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val authState by authViewModel.state.collectAsStateWithLifecycle()
            val socialState by socialViewModel.state.collectAsStateWithLifecycle()
            EatTheme(accent = Color(state.themeColor)) {
                AuthGate(state = authState, actions = authViewModel) {
                    EatApp(state = state, actions = viewModel, authState = authState, authActions = authViewModel, socialState = socialState, socialActions = socialViewModel)
                }
            }
        }
    }
}
