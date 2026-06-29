package com.example.services

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Representation of an authenticated user in the system.
 */
data class User(
    val uid: String,
    val phoneNumber: String,
    val displayName: String = "",
    val email: String = "",
    val profilePictureUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val loginMethod: String = "phone" // "phone", "email", "guest"
)

/**
 * Exception thrown when the verification code is invalid or has expired.
 */
class FirebaseAuthInvalidCodeException(message: String) : Exception(message)

/**
 * Exception thrown for generic network/auth errors.
 */
class FirebaseAuthException(val errorCode: String, message: String) : Exception(message)

/**
 * Helper extension to await standard Google Tasks using Kotlin coroutines
 * without requiring the kotlinx-coroutines-play-services dependency.
 */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            continuation.resume(task.result)
        } else {
            val exception = task.exception ?: Exception("Unknown Firebase Task error")
            continuation.resumeWithException(exception)
        }
    }
}

/**
 * Custom Firebase-style Authentication service to handle multiple auth flows
 * (Phone OTP, Email Login/Signup, Guest) and persistent Firestore profiles.
 */
class AuthService private constructor() {

    private val _currentUserState = MutableStateFlow<User?>(null)
    private val authStateFlow = _currentUserState.asStateFlow()

    private var sharedPreferences: SharedPreferences? = null
    private var isFirebaseAvailable = false

    companion object {
        private const val TAG = "AuthService"
        
        @Volatile
        private var instance: AuthService? = null

        fun getInstance(): AuthService {
            return instance ?: synchronized(this) {
                instance ?: AuthService().also { instance = it }
            }
        }
    }

    /**
     * Initializes the service with app context. Automatically checks for a valid
     * Firebase configuration and initializes if present; otherwise fallback to Simulator.
     */
    fun initialize(context: Context) {
        val appContext = context.applicationContext
        sharedPreferences = appContext.getSharedPreferences("mumbai_sathi_prefs", Context.MODE_PRIVATE)
        
        // Dynamic detection of Firebase App availability
        try {
            val app = FirebaseApp.initializeApp(appContext)
            if (app != null) {
                isFirebaseAvailable = true
                Log.d(TAG, "Firebase successfully initialized! Using real auth and firestore.")
            } else {
                isFirebaseAvailable = FirebaseApp.getApps(appContext).isNotEmpty()
            }
        } catch (e: Exception) {
            isFirebaseAvailable = false
            Log.w(TAG, "Firebase App initialization skipped/failed. Falling back to high-fidelity Simulator. Reason: ${e.message}")
        }

        loadSavedUser()
    }

    private fun loadSavedUser() {
        if (isFirebaseAvailable) {
            try {
                val firebaseUser = FirebaseAuth.getInstance().currentUser
                if (firebaseUser != null) {
                    val prefs = sharedPreferences
                    val loginMethod = prefs?.getString("loginMethod", "email") ?: "email"
                    val creationTime = prefs?.getLong("createdAt", System.currentTimeMillis()) ?: System.currentTimeMillis()
                    
                    _currentUserState.value = User(
                        uid = firebaseUser.uid,
                        phoneNumber = firebaseUser.phoneNumber ?: "",
                        displayName = firebaseUser.displayName ?: "",
                        email = firebaseUser.email ?: "",
                        profilePictureUrl = firebaseUser.photoUrl?.toString() ?: "",
                        createdAt = creationTime,
                        loginMethod = loginMethod
                    )
                    return
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load real Firebase User. Falling back to SharedPreferences.", e)
            }
        }

        // Simulator Fallback Loading
        val prefs = sharedPreferences ?: return
        val uid = prefs.getString("uid", null)
        if (uid != null) {
            val phone = prefs.getString("phone", "") ?: ""
            val name = prefs.getString("name", "") ?: ""
            val email = prefs.getString("email", "") ?: ""
            val pic = prefs.getString("profile_pic", "") ?: ""
            val creationTime = prefs.getLong("createdAt", System.currentTimeMillis())
            val loginMethod = prefs.getString("loginMethod", "phone") ?: "phone"
            
            _currentUserState.value = User(
                uid = uid,
                phoneNumber = phone,
                displayName = name,
                email = email,
                profilePictureUrl = pic,
                createdAt = creationTime,
                loginMethod = loginMethod
            )
        }
    }

    private fun saveUserToPreferences(user: User) {
        val prefs = sharedPreferences ?: return
        prefs.edit().apply {
            putString("uid", user.uid)
            putString("phone", user.phoneNumber)
            putString("name", user.displayName)
            putString("email", user.email)
            putString("profile_pic", user.profilePictureUrl)
            putLong("createdAt", user.createdAt)
            putString("loginMethod", user.loginMethod)
            apply()
        }
    }

    private fun clearUserFromPreferences() {
        val prefs = sharedPreferences ?: return
        prefs.edit().apply {
            remove("uid")
            remove("phone")
            remove("name")
            remove("email")
            remove("profile_pic")
            remove("createdAt")
            remove("loginMethod")
            apply()
        }
    }

    /**
     * Store user profile data in Firestore (real mode) or locally (simulated mode).
     */
    private suspend fun storeProfile(user: User) {
        if (isFirebaseAvailable) {
            try {
                val db = FirebaseFirestore.getInstance()
                val profileMap = hashMapOf(
                    "uid" to user.uid,
                    "name" to user.displayName,
                    "email" to user.email,
                    "phone" to user.phoneNumber,
                    "photoUrl" to user.profilePictureUrl,
                    "createdAt" to user.createdAt,
                    "loginMethod" to user.loginMethod
                )
                db.collection("users").document(user.uid).set(profileMap).await()
                Log.d(TAG, "Profile successfully stored in Cloud Firestore.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to store profile in Firestore: ${e.message}", e)
            }
        }
    }

    /**
     * Simulates sending an OTP to the given phone number.
     * Returns a mock [verificationId] upon success.
     */
    suspend fun sendOtp(phoneNumber: String): String {
        delay(1200) // Realistic delay
        
        if (phoneNumber.length != 10) {
            throw FirebaseAuthException(
                "ERROR_INVALID_PHONE_NUMBER",
                "The format of the phone number is incorrect."
            )
        }
        
        return "verify_${phoneNumber}_id"
    }

    /**
     * Verifies the SMS code against the [verificationId].
     * Marks the user as logged in and records in local storage / firestore.
     */
    suspend fun verifyOtp(verificationId: String, smsCode: String): Boolean {
        delay(1200) // Realistic delay
        
        if (smsCode != "123456" && smsCode != "654321") {
            throw FirebaseAuthInvalidCodeException("The SMS verification code is invalid.")
        }
        
        val phoneSuffix = verificationId.removePrefix("verify_").removeSuffix("_id")
        val phoneNumber = if (phoneSuffix.length == 10) "+91$phoneSuffix" else "+919876543210"
        
        val loggedInUser = User(
            uid = "uid_phone_${System.currentTimeMillis()}",
            phoneNumber = phoneNumber,
            displayName = "Mumbaikar Citizen",
            createdAt = System.currentTimeMillis(),
            loginMethod = "phone"
        )
        
        _currentUserState.value = loggedInUser
        saveUserToPreferences(loggedInUser)
        storeProfile(loggedInUser)
        return true
    }

    /**
     * Log in a user using Email and Password.
     */
    suspend fun loginWithEmail(email: String, password: String): User {
        delay(1200) // Realistic delay
        
        if (email.isBlank() || password.isBlank()) {
            throw FirebaseAuthException("ERROR_INVALID_CREDENTIALS", "Email or password cannot be empty.")
        }

        if (isFirebaseAvailable) {
            try {
                val authResult = FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
                val firebaseUser = authResult.user ?: throw FirebaseAuthException("ERROR_USER_NOT_FOUND", "Failed to retrieve authenticated user.")
                
                // Fetch profile details from SharedPreferences / Firestore if exists
                val storedName = sharedPreferences?.getString("name", "") ?: ""
                val loggedInUser = User(
                    uid = firebaseUser.uid,
                    phoneNumber = firebaseUser.phoneNumber ?: "",
                    displayName = firebaseUser.displayName ?: storedName.ifBlank { "Mumbaikar Citizen" },
                    email = firebaseUser.email ?: email,
                    profilePictureUrl = firebaseUser.photoUrl?.toString() ?: "",
                    createdAt = System.currentTimeMillis(),
                    loginMethod = "email"
                )
                
                _currentUserState.value = loggedInUser
                saveUserToPreferences(loggedInUser)
                storeProfile(loggedInUser)
                return loggedInUser
            } catch (e: Exception) {
                throw FirebaseAuthException("ERROR_LOGIN_FAILED", e.message ?: "Authentication failed.")
            }
        } else {
            // Local Simulator Email Login
            val savedEmail = sharedPreferences?.getString("email", "") ?: ""
            val savedName = sharedPreferences?.getString("name", "") ?: ""
            
            val loggedInUser = User(
                uid = "uid_email_${System.currentTimeMillis()}",
                phoneNumber = "",
                displayName = savedName.ifBlank { "Mumbaikar Citizen" },
                email = email,
                createdAt = System.currentTimeMillis(),
                loginMethod = "email"
            )
            
            _currentUserState.value = loggedInUser
            saveUserToPreferences(loggedInUser)
            return loggedInUser
        }
    }

    /**
     * Sign up a new user using Name, Email, and Password.
     */
    suspend fun signUpWithEmail(fullName: String, email: String, password: String): User {
        delay(1500) // Realistic delay
        
        if (fullName.isBlank() || email.isBlank() || password.isBlank()) {
            throw FirebaseAuthException("ERROR_INVALID_CREDENTIALS", "All sign up fields are required.")
        }

        if (isFirebaseAvailable) {
            try {
                val authResult = FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).await()
                val firebaseUser = authResult.user ?: throw FirebaseAuthException("ERROR_SIGNUP_FAILED", "User creation failed.")
                
                // Update Firebase display name profile attribute
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(fullName)
                    .build()
                firebaseUser.updateProfile(profileUpdates).await()
                
                val newUser = User(
                    uid = firebaseUser.uid,
                    phoneNumber = "",
                    displayName = fullName,
                    email = email,
                    createdAt = System.currentTimeMillis(),
                    loginMethod = "email"
                )
                
                _currentUserState.value = newUser
                saveUserToPreferences(newUser)
                storeProfile(newUser)
                return newUser
            } catch (e: Exception) {
                throw FirebaseAuthException("ERROR_SIGNUP_FAILED", e.message ?: "Could not complete account creation.")
            }
        } else {
            // Local Simulator Sign Up
            val newUser = User(
                uid = "uid_email_${System.currentTimeMillis()}",
                phoneNumber = "",
                displayName = fullName,
                email = email,
                createdAt = System.currentTimeMillis(),
                loginMethod = "email"
            )
            
            _currentUserState.value = newUser
            saveUserToPreferences(newUser)
            return newUser
        }
    }

    /**
     * Continue anonymously as a Guest.
     */
    suspend fun loginAsGuest(): User {
        delay(800) // Fast realistic delay
        
        if (isFirebaseAvailable) {
            try {
                val authResult = FirebaseAuth.getInstance().signInAnonymously().await()
                val firebaseUser = authResult.user ?: throw FirebaseAuthException("ERROR_GUEST_FAILED", "Anonymous session failed.")
                
                val guestUser = User(
                    uid = firebaseUser.uid,
                    phoneNumber = "",
                    displayName = "Guest Mumbaikar",
                    email = "",
                    createdAt = System.currentTimeMillis(),
                    loginMethod = "guest"
                )
                
                _currentUserState.value = guestUser
                saveUserToPreferences(guestUser)
                storeProfile(guestUser)
                return guestUser
            } catch (e: Exception) {
                Log.w(TAG, "Real Firebase anonymous login failed. Creating local Guest session.", e)
            }
        }

        // Local Guest Session
        val guestUser = User(
            uid = "uid_guest_${System.currentTimeMillis()}",
            phoneNumber = "",
            displayName = "Guest Mumbaikar",
            email = "",
            createdAt = System.currentTimeMillis(),
            loginMethod = "guest"
        )
        
        _currentUserState.value = guestUser
        saveUserToPreferences(guestUser)
        return guestUser
    }

    /**
     * Signs out the current user from Firebase and local device session.
     */
    suspend fun signOut() {
        delay(600)
        if (isFirebaseAvailable) {
            try {
                FirebaseAuth.getInstance().signOut()
            } catch (e: Exception) {
                Log.e(TAG, "Error signing out from FirebaseAuth", e)
            }
        }
        _currentUserState.value = null
        clearUserFromPreferences()
    }

    /**
     * Returns the currently signed-in user, if any.
     */
    fun currentUser(): User? {
        return _currentUserState.value
    }

    /**
     * Updates the user's profile details.
     */
    suspend fun updateUserProfile(displayName: String, email: String, profilePictureUrl: String? = null) {
        delay(800)
        val current = _currentUserState.value
        if (current != null) {
            val updated = current.copy(
                displayName = displayName,
                email = email,
                profilePictureUrl = profilePictureUrl ?: current.profilePictureUrl
            )
            
            if (isFirebaseAvailable) {
                try {
                    val firebaseUser = FirebaseAuth.getInstance().currentUser
                    if (firebaseUser != null) {
                        val profileUpdates = UserProfileChangeRequest.Builder()
                            .setDisplayName(displayName)
                        if (profilePictureUrl != null) {
                            profileUpdates.setPhotoUri(Uri.parse(profilePictureUrl))
                        }
                        firebaseUser.updateProfile(profileUpdates.build()).await()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to update Firebase Auth user profile profile attributes.", e)
                }
            }
            
            _currentUserState.value = updated
            saveUserToPreferences(updated)
            storeProfile(updated)
        }
    }

    /**
     * Emits authentication state changes reactively.
     */
    fun authStateChanges(): Flow<User?> {
        return authStateFlow
    }
}
