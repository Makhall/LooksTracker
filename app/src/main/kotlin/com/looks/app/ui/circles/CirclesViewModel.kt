package com.looks.app.ui.circles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleMember
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import com.looks.app.data.InviteCreated
import com.looks.app.data.Place
import com.looks.app.data.PlacesRepository
import com.looks.app.data.SharePrefsRepository
import com.looks.app.data.WorkerException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CirclesUiState(
  val loading: Boolean = true,
  val myUid: String? = null,
  val circles: List<CircleSummary> = emptyList(),
  val selected: CircleSummary? = null,
  val members: List<CircleMember> = emptyList(),
  val places: List<Place> = emptyList(),
  val invite: InviteCreated? = null,
  val busy: Boolean = false,
  val error: String? = null,
  val message: String? = null,
  val permissionsPrompt: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CirclesViewModel(
  private val repository: CirclesRepository,
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val sharePrefsRepository: SharePrefsRepository = SharePrefsRepository(),
  private val placesRepository: PlacesRepository = PlacesRepository(),
) : ViewModel() {

  private val uid = auth.currentUser?.uid
  private val selectedId = MutableStateFlow<String?>(null)
  private val _state = MutableStateFlow(CirclesUiState(loading = uid != null, myUid = uid))
  val uiState: StateFlow<CirclesUiState> = _state.asStateFlow()

  init {
    if (uid == null) {
      _state.update { it.copy(loading = false) }
    } else {
      viewModelScope.launch {
        repository.circles(uid)
          .catch { error ->
            _state.update { it.copy(loading = false, error = messageFor(error)) }
          }
          .collect { circles ->
            _state.update { it.copy(circles = circles, loading = false) }
          }
      }

      viewModelScope.launch {
        selectedId
          .flatMapLatest { circleId ->
            if (circleId == null) {
              flowOf(emptyList())
            } else {
              repository.members(circleId).catch {
                _state.update { state -> state.copy(error = messageFor(it)) }
                emit(emptyList())
              }
            }
          }
          .collect { members ->
            _state.update { it.copy(members = members) }
          }
      }

      viewModelScope.launch {
        selectedId
          .flatMapLatest { circleId ->
            if (circleId == null) {
              flowOf(emptyList())
            } else {
              placesRepository.places(circleId).catch {
                emit(emptyList())
              }
            }
          }
          .collect { places ->
            _state.update { it.copy(places = places) }
          }
      }
    }
  }

  fun open(circle: CircleSummary) {
    selectedId.value = circle.id
    _state.update {
      it.copy(selected = circle, invite = null, error = null, message = null)
    }
  }

  fun closeDetail() {
    selectedId.value = null
    _state.update {
      it.copy(selected = null, members = emptyList(), places = emptyList(), invite = null, error = null)
    }
  }

  fun createCircle(name: String) {
    if (name.isBlank()) return showError("Enter a circle name.")
    perform {
      val created = repository.createCircle(name.trim())
      runCatching {
        sharePrefsRepository.updatePrefs(
          circleId = created.circleId,
          liveEnabled = true,
          expiresAtMs = 0L,
          historyRecordEnabled = true,
          historyVisible = true,
        )
      }
      selectedId.value = created.circleId
      _state.update {
        it.copy(
          selected = CircleSummary(created.circleId, created.name, created.role),
          message = "Circle created.",
          permissionsPrompt = true,
        )
      }
    }
  }

  fun joinCircle(code: String) {
    val pin = code.filter(Char::isDigit)
    if (pin.length != 6) return showError("Enter the 6-digit PIN.")
    perform {
      val result = repository.redeem(pin)
      runCatching {
        sharePrefsRepository.updatePrefs(
          circleId = result.circleId,
          liveEnabled = true,
          expiresAtMs = 0L,
          historyRecordEnabled = true,
          historyVisible = true,
        )
      }
      selectedId.value = result.circleId
      _state.update {
        it.copy(
          selected = CircleSummary(result.circleId, result.circleName, result.role),
          message = if (result.alreadyMember) {
            "You are already a member of ${result.circleName}."
          } else {
            "Joined ${result.circleName}."
          },
          permissionsPrompt = !result.alreadyMember,
        )
      }
    }
  }

  fun createInvite() {
    val circle = _state.value.selected ?: return
    perform {
      val invite = repository.createInvite(circle.id)
      _state.update { it.copy(invite = invite) }
    }
  }

  fun dismissInvite() {
    _state.update { it.copy(invite = null) }
  }

  fun consumePermissionsPrompt() {
    _state.update { it.copy(permissionsPrompt = false) }
  }

  fun leaveCircle() {
    val circle = _state.value.selected ?: return
    perform {
      repository.leave(circle.id)
      selectedId.value = null
      _state.update {
        it.copy(
          selected = null,
          members = emptyList(),
          invite = null,
          message = "Left the circle.",
        )
      }
    }
  }

  fun removeMember(memberUid: String) {
    val circle = _state.value.selected ?: return
    perform {
      repository.removeMember(circle.id, memberUid)
      _state.update { it.copy(message = "Member removed.") }
    }
  }

  fun clearMessages() {
    _state.update { it.copy(error = null, message = null) }
  }

  private fun showError(message: String) {
    _state.update { it.copy(error = message, message = null) }
  }

  private fun perform(block: suspend () -> Unit) {
    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        block()
        _state.update { it.copy(busy = false) }
      } catch (t: Throwable) {
        _state.update { it.copy(busy = false, error = messageFor(t)) }
      }
    }
  }
}

internal fun messageFor(t: Throwable): String = when (t) {
  is WorkerException -> when (t.code) {
    "not_member", "not_owner" -> "Only the circle owner can do that."
    "rate_limited" -> "Too many attempts. Try again in 10 minutes."
    "invite_not_found" -> "That PIN is not valid."
    "invite_expired" -> "That PIN has expired. Ask for a new one."
    "invite_used" -> "That PIN has already been used."
    "invite_revoked" -> "That PIN was replaced. Ask for a new one."
    "invite_conflict" -> "That PIN could not be used. Ask for a new one."
    "owner_transfer_required" -> "As owner, remove the other members before leaving."
    "circle_unavailable" -> "This circle is no longer available."
    "unauthorized" -> "Session expired. Sign in again."
    "invalid_code" -> "Enter the 6-digit PIN."
    "invalid_name" -> "Enter a circle name (1-60 characters)."
    else -> "Request failed (${t.code})."
  }
  is FirebaseNetworkException -> "Network error. Check your connection."
  else -> t.localizedMessage ?: "Something went wrong."
}
