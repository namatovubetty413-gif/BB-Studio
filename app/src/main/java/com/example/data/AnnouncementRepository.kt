package com.example.data

import com.example.model.AnnouncementItem
import com.example.model.BbCatalog
import com.example.model.NewAnnouncementDraft
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AnnouncementRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google to continue.")
  }

  private fun requireAdminId(): String {
    val user =
      auth.currentUser ?: throw IllegalStateException("Please sign in with Google to continue.")
    val isVerifiedAdmin =
      user.email?.trim()?.equals(BbCatalog.ADMIN_EMAIL, ignoreCase = true) == true &&
        user.isEmailVerified
    check(isVerifiedAdmin) { "Only the BB Studios admin can broadcast announcements." }
    return user.uid
  }

  fun observeAnnouncements(includeAllForAdmin: Boolean): Flow<List<AnnouncementItem>> = flow {
    val uid = requireUserId()
    val path = "announcements"
    val query =
      if (includeAllForAdmin) db.collection(path)
      else db.collection(path).whereEqualTo("visibility", BbCatalog.VISIBILITY_PUBLIC)

    emitAll(
      query
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .map { parseAnnouncement(it) }
            .sortedWith(
              compareByDescending<AnnouncementItem> { it.sortTimestampMillis }.thenBy { it.title }
            )
        }
        .catch { error ->
          val fsError = unwrapFirestoreError(error)
          if (fsError == null && error is CancellationException) throw error
          val toLog = fsError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun broadcastAnnouncement(draft: NewAnnouncementDraft): Result<AnnouncementItem> =
    withContext(Dispatchers.IO) {
      var announcementId = ""
      try {
        val adminUid = requireAdminId()
        val title = draft.title.trim()
        val message = draft.message.trim()
        require(title.length in 1..BbCatalog.MAX_ANNOUNCEMENT_TITLE_LEN) {
          "Title must be 1–${BbCatalog.MAX_ANNOUNCEMENT_TITLE_LEN} characters."
        }
        require(message.length in 1..BbCatalog.MAX_ANNOUNCEMENT_MESSAGE_LEN) {
          "Message must be 1–${BbCatalog.MAX_ANNOUNCEMENT_MESSAGE_LEN} characters."
        }

        announcementId = "ann_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val payload =
          mapOf(
            "title" to title,
            "message" to message,
            "visibility" to BbCatalog.VISIBILITY_PUBLIC,
            "createdBy" to adminUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        db.collection("announcements").document(announcementId).set(payload).await()

        Result.success(
          AnnouncementItem(
            id = announcementId,
            title = title,
            message = message,
            visibility = BbCatalog.VISIBILITY_PUBLIC,
            createdBy = adminUid,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "announcements/$announcementId")
        Result.failure(e)
      }
    }

  suspend fun deleteAnnouncement(announcementId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val path = "announcements/$announcementId"
      try {
        requireAdminId()
        require(announcementId.isNotBlank() && announcementId.length <= 128) {
          "Invalid announcement ID."
        }
        db.collection("announcements").document(announcementId).delete().await()
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, path)
        Result.failure(e)
      }
    }

  private fun parseAnnouncement(doc: DocumentSnapshot): AnnouncementItem {
    val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
    return AnnouncementItem(
      id = doc.id,
      title = (data["title"] as? String).orEmpty(),
      message = (data["message"] as? String).orEmpty(),
      visibility = (data["visibility"] as? String).orEmpty(),
      createdBy = (data["createdBy"] as? String).orEmpty(),
      createdAt = data["createdAt"] as? Timestamp,
      updatedAt = data["updatedAt"] as? Timestamp,
    )
  }

  private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
    return generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
  }
}
