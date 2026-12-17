package org.polyfrost.polyplus.client.social

import org.polyfrost.polyplus.libs.ktor.client.request.HttpRequestBuilder
import org.polyfrost.polyplus.libs.ktor.client.request.header
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.minecraft.client.Minecraft
import org.apache.logging.log4j.LogManager
import org.polyfrost.polyplus.client.PolyPlusClient
import org.polyfrost.polyplus.client.network.http.GroupsApi
import org.polyfrost.polyplus.privacy.PrivacyConsent

object ChatIdentity {
    private val LOGGER = LogManager.getLogger()

    private val _actAs = MutableStateFlow<String?>(null)
    val actAs = _actAs.asStateFlow()

    private val _delegations = MutableStateFlow<List<String>>(emptyList())
    val delegations = _delegations.asStateFlow()
    @Volatile private var delegationAccount: String? = null

    fun localId(): String = runCatching { Minecraft.getInstance().user.profileId.toString() }.getOrDefault("")

    private fun activeOwner(): String? = _actAs.value?.takeIf {
        delegationAccount == localId() && PrivacyConsent.allowsOnlineServices() && it in _delegations.value
    }

    fun selfId(): String = activeOwner() ?: localId()

    fun refreshDelegations() = PolyPlusClient.SCOPE.launch {
        val account = localId()
        val online = account.isNotBlank() && PrivacyConsent.allowsOnlineServices()
        if (!online || delegationAccount != account) {
            delegationAccount = null
            _actAs.value = null
            _delegations.value = emptyList()
        }
        if (!online) return@launch
        GroupsApi.delegations()
            .onSuccess { owners ->
                if (account != localId() || !PrivacyConsent.allowsOnlineServices()) return@onSuccess
                delegationAccount = account
                _delegations.value = owners
                PlayerNamesRepository.resolve(owners)
                if (_actAs.value !in owners) switchTo(null)
            }
            .onFailure { LOGGER.error("Failed to load chat delegations", it) }
    }

    fun switchTo(owner: String?) {
        if (owner != null && (owner !in _delegations.value || delegationAccount != localId() ||
                !PrivacyConsent.allowsOnlineServices())) return
        if (_actAs.value == owner) return
        _actAs.value = owner
        GroupsRepository.reset()
        SpecialChatRepository.refreshTargets()
    }

    fun HttpRequestBuilder.applyActAs() {
        activeOwner()?.let { header("x-polyplus-act-as", it) }
    }
}
