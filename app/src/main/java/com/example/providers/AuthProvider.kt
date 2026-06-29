package com.example.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.services.AuthService
import com.example.services.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Representation of the different Authentication States.
 */
sealed interface AuthState {
    object Unauthenticated : AuthState
    object Loading : AuthState
    data class OtpSent(val verificationId: String, val phoneNumber: String) : AuthState
    data class Authenticated(val user: User) : AuthState
    data class Error(val message: String) : AuthState
}

/**
 * Modern State Provider and ViewModel for Authentication.
 */
class AuthViewModel(
    private val authService: AuthService = AuthService.getInstance()
) : ViewModel() {

    private val _state = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    // Store the verification flow details internally
    private var currentVerificationId: String? = null
    private var currentPhoneNumber: String? = null

    init {
        // Automatically sync auth state with the AuthService stream
        viewModelScope.launch {
            authService.authStateChanges().collectLatest { user ->
                if (user != null) {
                    _state.value = AuthState.Authenticated(user)
                } else if (_state.value is AuthState.Authenticated) {
                    _state.value = AuthState.Unauthenticated
                }
            }
        }
    }

    /**
     * Initiates the OTP sending flow.
     */
    fun sendOtp(phoneNumber: String) {
        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                val verificationId = authService.sendOtp(phoneNumber)
                currentVerificationId = verificationId
                currentPhoneNumber = phoneNumber
                _state.value = AuthState.OtpSent(verificationId, phoneNumber)
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Failed to send OTP. Please try again.")
            }
        }
    }

    /**
     * Verifies the OTP entered by the user.
     */
    fun verifyOtp(smsCode: String) {
        val verificationId = currentVerificationId
        if (verificationId == null) {
            _state.value = AuthState.Error("No active verification session. Please request a new OTP.")
            return
        }

        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                val success = authService.verifyOtp(verificationId, smsCode)
                if (success) {
                    val user = authService.currentUser()
                    if (user != null) {
                        _state.value = AuthState.Authenticated(user)
                    } else {
                        _state.value = AuthState.Unauthenticated
                    }
                } else {
                    _state.value = AuthState.Error("Incorrect OTP verification. Please double-check.")
                }
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Verification failed. Please check the code.")
            }
        }
    }

    /**
     * Authenticates with email and password.
     */
    fun loginWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                val user = authService.loginWithEmail(email, password)
                _state.value = AuthState.Authenticated(user)
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Email login failed. Please try again.")
            }
        }
    }

    /**
     * Registers a new user with name, email, and password.
     */
    fun signUpWithEmail(fullName: String, email: String, password: String) {
        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                val user = authService.signUpWithEmail(fullName, email, password)
                _state.value = AuthState.Authenticated(user)
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Sign up failed. Please try again.")
            }
        }
    }

    /**
     * Authenticates as a guest user.
     */
    fun loginAsGuest() {
        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                val user = authService.loginAsGuest()
                _state.value = AuthState.Authenticated(user)
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Guest login failed. Please try again.")
            }
        }
    }

    /**
     * Clears error states and resets to Unauthenticated.
     */
    fun clearError() {
        if (_state.value is AuthState.Error) {
            _state.value = AuthState.Unauthenticated
        }
    }

    /**
     * Sign out / Logout the current user session.
     */
    fun logout() {
        viewModelScope.launch {
            _state.value = AuthState.Loading
            try {
                authService.signOut()
                currentVerificationId = null
                currentPhoneNumber = null
                _state.value = AuthState.Unauthenticated
            } catch (e: Exception) {
                _state.value = AuthState.Error(e.message ?: "Sign out failed.")
            }
        }
    }
}
