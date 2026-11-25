package com.example.data.repository

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.R
import com.example.config.NearbestConfig
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AbuseReport
import com.example.data.model.InputSanitizer
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.data.model.Review
import com.example.data.model.ReviewToken
import com.example.data.model.SubscriptionRecord
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.UUID

class NearbestRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun deviceFingerprint(): String {
        val androidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = "${Build.MANUFACTURER}_${Build.MODEL}_$androidId"
        return InputSanitizer.cleanIdKey(raw).ifBlank { "android_device" }
    }

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(NearbestConfig.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified
    }

    // --- User Profile ---

    suspend fun ensureUserProfile(preferredLang: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val user = auth.currentUser!!
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to InputSanitizer.cleanText(user.displayName ?: "Nearbest User", 100).ifBlank { "Nearbest User" },
                    "email" to InputSanitizer.cleanText(user.email ?: "", 160),
                    "preferredLang" to preferredLang.take(10),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "preferredLang" to preferredLang.take(10),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Places ---

    fun observeActivePlaces(): Flow<List<Place>> = flow {
        requireUserId()
        val path = "places"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", "active")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Place::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeOwnerPlaces(ownerId: String): Flow<List<Place>> = flow {
        val uid = requireUserId()
        check(uid == ownerId) { "Refusing cross-user place observation." }
        val path = "places"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Place::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllPlacesAdmin(): Flow<List<Place>> = flow {
        requireUserId()
        val path = "places"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Place::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createPlace(
        name: String,
        category: String,
        description: String,
        countryCode: String,
        phoneCode: String,
        businessPhone: String,
        village: String,
        city: String,
        district: String,
        governorate: String,
        country: String,
        latitude: Double?,
        longitude: Double?,
        logoUri: String?,
        photoUris: List<String>
    ): Result<String> {
        val cleanName = InputSanitizer.cleanText(name, 120)
        val cleanCat = InputSanitizer.cleanText(category, 60)
        val cleanPhone = InputSanitizer.cleanText(businessPhone, 30)
        val cleanCountry = InputSanitizer.cleanText(country, 100)
        if (cleanName.length < 2 || cleanCat.isBlank() || cleanPhone.length < 4 || cleanCountry.length < 2) {
            return Result.failure(IllegalArgumentException("Please fill all required place fields."))
        }

        val docId = "place_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "places/$docId"
        return try {
            val uid = requireUserId()
            val payload = buildMap<String, Any> {
                put("ownerId", uid)
                put("name", cleanName)
                put("category", cleanCat)
                val cleanDesc = InputSanitizer.cleanText(description, 400)
                if (cleanDesc.isNotEmpty()) put("description", cleanDesc)
                put("countryCode", countryCode.uppercase().take(5).ifBlank { "EG" })
                put("phoneCode", phoneCode.take(8).ifBlank { "+20" })
                put("businessPhone", cleanPhone)
                val v = InputSanitizer.cleanText(village, 100)
                val c = InputSanitizer.cleanText(city, 100)
                val d = InputSanitizer.cleanText(district, 100)
                val g = InputSanitizer.cleanText(governorate, 100)
                if (v.isNotEmpty()) put("village", v)
                if (c.isNotEmpty()) put("city", c)
                if (d.isNotEmpty()) put("district", d)
                if (g.isNotEmpty()) put("governorate", g)
                put("country", cleanCountry)
                if (latitude != null && longitude != null) {
                    put("latitude", latitude)
                    put("longitude", longitude)
                }
                if (!logoUri.isNullOrBlank()) put("logoUri", logoUri.take(1000))
                val filteredPhotos = photoUris.filter { it.isNotBlank() }.take(5)
                if (filteredPhotos.isNotEmpty()) put("photoUris", filteredPhotos)
                put("status", "active")
                put("sponsored", false)
                put("verifiedBadge", false)
                put("verifiedCount", 0L)
                put("ratingSum", 0.0)
                put("recommendCount", 0L)
                put("opinionCount", 0L)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("places").document(docId).set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Reviews & Trust Rules ---

    fun observePlaceReviews(placeId: String): Flow<List<Review>> = flow {
        requireUserId()
        val path = "places/$placeId/reviews"
        emitAll(
            db.collection("places").document(placeId).collection("reviews")
                .whereEqualTo("status", "published")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun submitVerifiedReview(
        placeId: String,
        rating: Int,
        recommends: Boolean,
        comment: String,
        invoiceOrTokenInput: String
    ): Result<Boolean> {
        val cleanComment = InputSanitizer.cleanText(comment, 1000)
        val invoiceKey = InputSanitizer.cleanIdKey(invoiceOrTokenInput)
        if (rating !in 1..10) return Result.failure(IllegalArgumentException("Rating must be between 1 and 10."))
        if (cleanComment.length < 3) return Result.failure(IllegalArgumentException("Comment is too short."))
        if (invoiceKey.length < 3) return Result.failure(IllegalArgumentException("Valid invoice number or one-time token is required."))

        val path = "places/$placeId/reviews"
        return try {
            val uid = requireUserId()
            val displayName = InputSanitizer.cleanText(auth.currentUser?.displayName ?: "Verified Buyer", 100).ifBlank { "Verified Buyer" }
            val fingerprint = deviceFingerprint()

            // Suspicious burst pattern detection: count same-day reviews on this place
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.time
            val recentSnap = db.collection("places").document(placeId)
                .collection("reviews")
                .whereEqualTo("status", "published")
                .get()
                .await()
            val sameDayFromDeviceOrUser = recentSnap.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .count { r ->
                    val created = r.createdAt?.toDate()
                    created != null && !created.before(startOfDay) &&
                        (r.authorId == uid || r.deviceFingerprint == fingerprint)
                }
            val suspicious = sameDayFromDeviceOrUser >= NearbestConfig.MAX_SAME_DAY_REVIEWS_BEFORE_FLAG

            val reviewId = "rev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val placeRef = db.collection("places").document(placeId)
            val usedInvoiceRef = placeRef.collection("used_invoices").document(invoiceKey)
            val reviewRef = placeRef.collection("reviews").document(reviewId)
            val tokenRef = placeRef.collection("review_tokens").document(invoiceKey)

            db.runTransaction { tx ->
                val placeSnap = tx.get(placeRef)
                if (!placeSnap.exists()) throw IllegalStateException("Place not found.")
                val usedSnap = tx.get(usedInvoiceRef)
                if (usedSnap.exists()) {
                    throw IllegalStateException("This invoice or token has already been used for a review.")
                }

                // If the input matches an owner-issued one-time token, ensure it wasn't redeemed yet
                val tokenSnap = tx.get(tokenRef)
                if (tokenSnap.exists()) {
                    val tokenStatus = tokenSnap.getString("status")
                    if (tokenStatus != "issued") {
                        throw IllegalStateException("This one-time review token has already been redeemed.")
                    }
                    tx.update(
                        tokenRef,
                        mapOf(
                            "status" to "redeemed",
                            "redeemedBy" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val currentCount = placeSnap.getLong("verifiedCount") ?: 0L
                val currentSum = placeSnap.getDouble("ratingSum") ?: 0.0
                val currentRec = placeSnap.getLong("recommendCount") ?: 0L

                tx.set(
                    usedInvoiceRef,
                    mapOf(
                        "placeId" to placeId,
                        "usedBy" to uid,
                        "reviewId" to reviewId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    reviewRef,
                    mapOf(
                        "placeId" to placeId,
                        "authorId" to uid,
                        "authorName" to displayName,
                        "kind" to "verified",
                        "rating" to rating.toLong(),
                        "recommends" to recommends,
                        "comment" to cleanComment,
                        "invoiceKey" to invoiceKey,
                        "deviceFingerprint" to fingerprint,
                        "suspiciousFlag" to suspicious,
                        "status" to "published",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    placeRef,
                    mapOf(
                        "verifiedCount" to (currentCount + 1L),
                        "ratingSum" to (currentSum + rating.toDouble()),
                        "recommendCount" to (currentRec + if (recommends) 1L else 0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(suspicious)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitPublicOpinion(
        placeId: String,
        recommends: Boolean,
        comment: String
    ): Result<Unit> {
        val cleanComment = InputSanitizer.cleanText(comment, 1000)
        if (cleanComment.length < 3) return Result.failure(IllegalArgumentException("Comment is too short."))

        val path = "places/$placeId/reviews"
        return try {
            val uid = requireUserId()
            val displayName = InputSanitizer.cleanText(auth.currentUser?.displayName ?: "Community Member", 100)
                .ifBlank { "Community Member" }
            val reviewId = "op_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val placeRef = db.collection("places").document(placeId)
            val reviewRef = placeRef.collection("reviews").document(reviewId)

            db.runTransaction { tx ->
                val placeSnap = tx.get(placeRef)
                if (!placeSnap.exists()) throw IllegalStateException("Place not found.")
                val currentOpinionCount = placeSnap.getLong("opinionCount") ?: 0L

                tx.set(
                    reviewRef,
                    mapOf(
                        "placeId" to placeId,
                        "authorId" to uid,
                        "authorName" to displayName,
                        "kind" to "opinion",
                        "rating" to 0L,
                        "recommends" to recommends,
                        "comment" to cleanComment,
                        "deviceFingerprint" to deviceFingerprint(),
                        "suspiciousFlag" to false,
                        "status" to "published",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    placeRef,
                    mapOf(
                        "opinionCount" to (currentOpinionCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun postOwnerReply(placeId: String, reviewId: String, reply: String): Result<Unit> {
        val cleanReply = InputSanitizer.cleanText(reply, 600)
        if (cleanReply.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty."))
        val path = "places/$placeId/reviews/$reviewId"
        return try {
            requireUserId()
            db.collection("places").document(placeId)
                .collection("reviews").document(reviewId)
                .update(
                    mapOf(
                        "ownerReply" to cleanReply,
                        "ownerRepliedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Owner One-Time Review Tokens ---

    fun observeOwnerReviewTokens(placeId: String, ownerId: String): Flow<List<ReviewToken>> = flow {
        val uid = requireUserId()
        check(uid == ownerId) { "Refusing cross-owner token observation." }
        val path = "places/$placeId/review_tokens"
        emitAll(
            db.collection("places").document(placeId).collection("review_tokens")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ReviewToken::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun generateReviewToken(placeId: String): Result<String> {
        val code = "NB_${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
        val path = "places/$placeId/review_tokens/$code"
        return try {
            val uid = requireUserId()
            db.collection("places").document(placeId)
                .collection("review_tokens").document(code)
                .set(
                    mapOf(
                        "placeId" to placeId,
                        "ownerId" to uid,
                        "code" to code,
                        "status" to "issued",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Abuse Reports ---

    suspend fun submitAbuseReport(placeId: String, reviewId: String, reason: String): Result<Unit> {
        val cleanReason = InputSanitizer.cleanText(reason, 500)
        if (cleanReason.length < 3) return Result.failure(IllegalArgumentException("Please provide a reason."))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "reports/$reportId"
        return try {
            val uid = requireUserId()
            db.collection("reports").document(reportId).set(
                mapOf(
                    "reporterId" to uid,
                    "placeId" to placeId,
                    "reviewId" to reviewId,
                    "reason" to cleanReason,
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAdminReports(): Flow<List<AbuseReport>> = flow {
        requireUserId()
        val path = "reports"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AbuseReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun resolveReport(reportId: String, newStatus: String): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            requireUserId()
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Subscriptions ---

    fun observeMySubscriptions(ownerId: String): Flow<List<SubscriptionRecord>> = flow {
        val uid = requireUserId()
        check(uid == ownerId) { "Refusing cross-owner subscription read." }
        val path = "subscriptions"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubscriptionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createSubscription(
        placeId: String,
        planTier: NearbestConfig.PlanTier,
        businessSize: NearbestConfig.BusinessSize,
        countryCode: String,
        currency: String,
        amountLocal: Double,
        billingPhone: String,
        paymentProvider: String,
        firstMonthFreeApplied: Boolean
    ): Result<String> {
        val subId = "sub_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "subscriptions/$subId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val subRef = db.collection("subscriptions").document(subId)
            batch.set(
                subRef,
                mapOf(
                    "ownerId" to uid,
                    "placeId" to placeId,
                    "planTier" to planTier.id,
                    "businessSize" to businessSize.id,
                    "countryCode" to countryCode.uppercase(),
                    "currency" to currency.uppercase(),
                    "amountLocal" to amountLocal,
                    "billingPhone" to InputSanitizer.cleanText(billingPhone, 30),
                    "paymentProvider" to paymentProvider,
                    "sponsored" to planTier.sponsored,
                    "firstMonthFreeApplied" to firstMonthFreeApplied,
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (planTier.sponsored) {
                val placeRef = db.collection("places").document(placeId)
                batch.update(
                    placeRef,
                    mapOf(
                        "sponsored" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(subId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelSubscription(subscriptionId: String, placeId: String): Result<Unit> {
        val path = "subscriptions/$subscriptionId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("subscriptions").document(subscriptionId),
                mapOf(
                    "status" to "cancelled",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("places").document(placeId),
                mapOf(
                    "sponsored" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Admin Live Config & Moderation ---

    fun observeLiveConfig(): Flow<LiveAppConfig> = flow {
        requireUserId()
        val path = "app_config"
        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap -> parseLiveConfig(snap.documents) }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseLiveConfig(docs: List<DocumentSnapshot>): LiveAppConfig {
        val settingsDoc = docs.firstOrNull { it.id == "settings" }
        val firstMonthFree = settingsDoc?.getBoolean("firstMonthFree") ?: NearbestConfig.FIRST_MONTH_FREE_DEFAULT
        val bayesianM = (settingsDoc?.get("bayesianM") as? Number)?.toInt() ?: NearbestConfig.DEFAULT_BAYESIAN_M
        val bayesianC = (settingsDoc?.get("bayesianC") as? Number)?.toDouble() ?: NearbestConfig.DEFAULT_BAYESIAN_C
        val categories = (settingsDoc?.get("categories") as? List<*>)
            ?.mapNotNull { it as? String }
            ?.takeIf { it.isNotEmpty() }
            ?: NearbestConfig.DEFAULT_CATEGORIES

        val rawCountries = settingsDoc?.get("countryPricing") as? List<*>
        val countries = rawCountries?.mapNotNull { item ->
            val map = item as? Map<String, Any?> ?: return@mapNotNull null
            NearbestConfig.CountryPricing(
                countryCode = map["countryCode"] as? String ?: return@mapNotNull null,
                countryNameAr = map["countryNameAr"] as? String ?: "",
                countryNameEn = map["countryNameEn"] as? String ?: "",
                phoneCode = map["phoneCode"] as? String ?: "+1",
                currency = map["currency"] as? String ?: "USD",
                pppMultiplier = (map["pppMultiplier"] as? Number)?.toDouble() ?: 1.0,
                fxPerUsd = (map["fxPerUsd"] as? Number)?.toDouble() ?: 1.0,
                smallThresholdLabel = map["smallThresholdLabel"] as? String ?: "",
                mediumThresholdLabel = map["mediumThresholdLabel"] as? String ?: "",
                supportsPaymobEgypt = map["supportsPaymobEgypt"] as? Boolean ?: false
            )
        }?.takeIf { it.isNotEmpty() } ?: NearbestConfig.DEFAULT_COUNTRY_PRICING

        val rawTranslations = settingsDoc?.get("translationOverrides") as? Map<String, Any?>
        val translationOverrides = rawTranslations?.mapNotNull { (lang, v) ->
            val inner = (v as? Map<String, Any?>)
                ?.mapNotNull { (k, str) -> (str as? String)?.let { k to it } }
                ?.toMap()
                ?: return@mapNotNull null
            lang to inner
        }?.toMap() ?: emptyMap()

        return LiveAppConfig(
            published = true,
            firstMonthFree = firstMonthFree,
            bayesianM = bayesianM,
            bayesianC = bayesianC,
            categories = categories,
            countryPricing = countries,
            translationOverrides = translationOverrides
        )
    }

    suspend fun saveAdminConfig(config: LiveAppConfig): Result<Unit> {
        val path = "app_config/settings"
        return try {
            requireUserId()
            val countryMaps = config.countryPricing.map { c ->
                mapOf(
                    "countryCode" to c.countryCode,
                    "countryNameAr" to c.countryNameAr,
                    "countryNameEn" to c.countryNameEn,
                    "phoneCode" to c.phoneCode,
                    "currency" to c.currency,
                    "pppMultiplier" to c.pppMultiplier,
                    "fxPerUsd" to c.fxPerUsd,
                    "smallThresholdLabel" to c.smallThresholdLabel,
                    "mediumThresholdLabel" to c.mediumThresholdLabel,
                    "supportsPaymobEgypt" to c.supportsPaymobEgypt
                )
            }
            db.collection("app_config").document("settings").set(
                mapOf(
                    "published" to true,
                    "firstMonthFree" to config.firstMonthFree,
                    "bayesianM" to config.bayesianM,
                    "bayesianC" to config.bayesianC,
                    "categories" to config.categories,
                    "countryPricing" to countryMaps,
                    "translationOverrides" to config.translationOverrides,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminTogglePlaceStatus(placeId: String, newStatus: String): Result<Unit> {
        val path = "places/$placeId"
        return try {
            requireUserId()
            db.collection("places").document(placeId).update(
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminTogglePlaceVerifiedBadge(placeId: String, verifiedBadge: Boolean): Result<Unit> {
        val path = "places/$placeId"
        return try {
            requireUserId()
            db.collection("places").document(placeId).update(
                mapOf("verifiedBadge" to verifiedBadge, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminModerateReview(placeId: String, reviewId: String, newStatus: String): Result<Unit> {
        val path = "places/$placeId/reviews/$reviewId"
        return try {
            requireUserId()
            db.collection("places").document(placeId)
                .collection("reviews").document(reviewId)
                .update(
                    mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser != null) {
            handleFirestoreError(toLog, op, path)
        }
    }
}
