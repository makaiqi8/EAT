package com.mashangkaifan.eat.feature.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mashangkaifan.eat.data.social.SocialRepository
import com.mashangkaifan.eat.data.social.SocialUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

interface SocialActions {
    fun search(publicCode: String)
    fun sendRequest(publicCode: String)
    fun accept(contactId: String)
    fun reject(contactId: String)
    fun createGathering(title: String, inviteeIds: List<String>, visibility: String)
    fun updateGathering(gatheringId: String, title: String, visibility: String)
    fun join(inviteCode: String)
    fun leave(gatheringId: String)
    fun end(gatheringId: String)
    fun refresh()
    fun clearError()
}

@HiltViewModel
class SocialViewModel @Inject constructor(private val repository: SocialRepository) : ViewModel(), SocialActions {
    val state = repository.observe().stateIn(viewModelScope, SharingStarted.Eagerly, SocialUiState(isLoading=true))
    init { refresh() }
    private fun run(message: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { action() }.onFailure { repository.setTransientError(it.message ?: message) }
        }
    }
    override fun search(publicCode: String) = run("搜索失败") { repository.search(publicCode) }
    override fun sendRequest(publicCode: String) = run("联系人请求失败") { repository.sendRequest(publicCode) }
    override fun accept(contactId: String) = run("接受联系人失败") { repository.accept(contactId) }
    override fun reject(contactId: String) = run("拒绝联系人失败") { repository.reject(contactId) }
    override fun createGathering(title: String, inviteeIds: List<String>, visibility: String) = run("创建聚会失败") { repository.createGathering(title, inviteeIds, visibility) }
    override fun updateGathering(gatheringId: String, title: String, visibility: String) = run("修改聚会失败") { repository.updateGathering(gatheringId, title, visibility) }
    override fun join(inviteCode: String) = run("加入聚会失败") { repository.join(inviteCode) }
    override fun leave(gatheringId: String) = run("退出聚会失败") { repository.leave(gatheringId) }
    override fun end(gatheringId: String) = run("结束聚会失败") { repository.end(gatheringId) }
    override fun refresh() = run("刷新联系人与聚会失败") { repository.refresh() }
    override fun clearError() = repository.clearTransientError()
}
