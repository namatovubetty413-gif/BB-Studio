package com.example.data

import com.example.model.BbCatalog
import com.example.model.TrackState
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BbStudiosRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun formatToday(): String {
    return SimpleDateFormat("MM/dd/yyyy", Locale.US).format(Date())
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val uid = user.uid
    val userPath = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid) { "Signed-in user mismatch" }

      val userRef = db.collection("users").document(uid)
      val userSnap = userRef.get().await()
      if (!userSnap.exists()) {
        val parts = (user.displayName ?: "").trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val isAdminEmail =
          user.email?.trim()?.equals(BbCatalog.ADMIN_EMAIL, ignoreCase = true) == true
        val firstName = parts.firstOrNull()?.take(80) ?: if (isAdminEmail) "Blessing" else "Listener"
        val lastName =
          if (parts.size > 1) parts.drop(1).joinToString(" ").take(80)
          else if (isAdminEmail) "Studio" else "User"
        val profileData =
          mapOf(
            "userId" to uid,
            "email" to (user.email ?: "").take(200),
            "firstName" to firstName,
            "lastName" to lastName,
            "registrationDate" to formatToday(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.set(profileData).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, userPath)
      Result.failure(e)
    }
  }

  fun observeProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user profile observation" }
    val path = "users/$uid"
    emitAll(
      db.collection("users")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObject(
            UserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreError(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeTrackStates(userId: String): Flow<Map<String, TrackState>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user trackStates observation" }
    val path = "users/$uid/trackStates"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("trackStates")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              TrackState::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .associateBy { it.trackId }
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreError(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun updateProfileName(firstName: String, lastName: String): Result<Unit> {
    val trimmedFirst = firstName.trim()
    val trimmedLast = lastName.trim()
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      require(trimmedFirst.length in 1..80) { "First name must be 1–80 characters." }
      require(trimmedLast.length in 1..80) { "Last name must be 1–80 characters." }
      path = "users/$uid"
      db.collection("users")
        .document(uid)
        .update(
          mapOf(
            "firstName" to trimmedFirst,
            "lastName" to trimmedLast,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun recordTrackPlay(trackId: String): Result<Unit> {
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trackStates/$trackId"
    return try {
      val uid = requireUserId()
      require(trackId.isNotBlank() && trackId.length <= 128) { "Invalid track ID" }
      path = "users/$uid/trackStates/$trackId"
      val ref = db.collection("users").document(uid).collection("trackStates").document(trackId)
      val snap = ref.get().await()
      if (snap.exists()) {
        ref
          .update(
            mapOf(
              "playCount" to FieldValue.increment(1L),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        ref
          .set(
            mapOf(
              "userId" to uid,
              "trackId" to trackId,
              "liked" to false,
              "playCount" to 1L,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleTrackLike(trackId: String, nextLiked: Boolean): Result<Unit> {
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/trackStates/$trackId"
    return try {
      val uid = requireUserId()
      require(trackId.isNotBlank() && trackId.length <= 128) { "Invalid track ID" }
      path = "users/$uid/trackStates/$trackId"
      val ref = db.collection("users").document(uid).collection("trackStates").document(trackId)
      val snap = ref.get().await()
      if (snap.exists()) {
        ref
          .update(
            mapOf(
              "liked" to nextLiked,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        ref
          .set(
            mapOf(
              "userId" to uid,
              "trackId" to trackId,
              "liked" to nextLiked,
              "playCount" to 0L,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
    return generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
  }
}
