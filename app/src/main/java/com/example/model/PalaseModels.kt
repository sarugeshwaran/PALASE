package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class RoleMode {
    TENANT,
    OWNER;

    companion object {
        fun fromRaw(raw: String): RoleMode =
            entries.firstOrNull { it.name == raw } ?: TENANT
    }
}

enum class SupportedLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val speechLocaleTag: String
) {
    ENGLISH("en", "English", "English", "en-IN"),
    TAMIL("ta", "Tamil", "தமிழ்", "ta-IN"),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN"),
    TELUGU("te", "Telugu", "తెలుగు", "te-IN"),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ", "kn-IN"),
    MALAYALAM("ml", "Malayalam", "മലയാളം", "ml-IN");

    companion object {
        fun fromCode(code: String): SupportedLanguage =
            entries.firstOrNull { it.code == code.lowercase(Locale.ROOT) } ?: ENGLISH
    }
}

enum class PropertyType(val label: String) {
    APARTMENT("Apartment"),
    VILLA("Villa"),
    INDEPENDENT_HOUSE("Independent House"),
    STUDIO("Studio"),
    DUPLEX("Duplex");

    companion object {
        fun fromRaw(raw: String): PropertyType =
            entries.firstOrNull { it.name == raw } ?: APARTMENT
    }
}

enum class FurnishingType(val label: String) {
    FURNISHED("Furnished"),
    SEMI_FURNISHED("Semi-Furnished"),
    UNFURNISHED("Unfurnished");

    companion object {
        fun fromRaw(raw: String): FurnishingType =
            entries.firstOrNull { it.name == raw } ?: SEMI_FURNISHED
    }
}

enum class ListingStatus(val label: String) {
    AVAILABLE("Available"),
    RENTED("Rented"),
    UNAVAILABLE("Unavailable");

    companion object {
        fun fromRaw(raw: String): ListingStatus =
            entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class VerifiedStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    OWNER_SELF_VERIFIED("ID Verified");

    companion object {
        fun fromRaw(raw: String): VerifiedStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_REVIEW
    }
}

enum class EnquiryStatus(val label: String) {
    OPEN("Open"),
    VISIT_SCHEDULED("Visit Scheduled"),
    CONFIRMED("Confirmed"),
    CANCELLED("Cancelled"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String): EnquiryStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Tenant",
    val roleMode: String = RoleMode.TENANT.name,
    val preferredLanguage: String = SupportedLanguage.ENGLISH.code,
    val maxBudget: Long = 30000L,
    val preferredBhk: Long = 0L,
    val preferredRadiusKm: Long = 5L,
    val preferredLocality: String? = null,
    val memoryConsent: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedProperty(
    @DocumentId val id: String = "",
    val propertyId: String = "",
    val title: String = "",
    val locality: String = "",
    val bhk: Long = 1L,
    val monthlyRent: Long = 0L,
    val advanceAmount: Long = 0L,
    val maintenanceMonthly: Long = 0L,
    val otherCharges: Long = 0L,
    val imageKey: String = "apartment",
    @ServerTimestamp val savedAt: Timestamp? = null
) {
    val monthlyTotal: Long get() = monthlyRent + maintenanceMonthly
    val initialMoveInCost: Long get() = monthlyRent + advanceAmount + maintenanceMonthly + otherCharges
}

@Keep
@IgnoreExtraProperties
data class AvailabilityAlert(
    @DocumentId val id: String = "",
    val locality: String = "",
    val maxRent: Long = 25000L,
    val minBhk: Long = 1L,
    val radiusKm: Long = 5L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RentalProperty(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerDisplayName: String = "",
    val title: String = "",
    val description: String = "",
    val locality: String = "",
    val city: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val bhk: Long = 1L,
    val propertyType: String = PropertyType.APARTMENT.name,
    val monthlyRent: Long = 0L,
    val advanceAmount: Long = 0L,
    val maintenanceMonthly: Long = 0L,
    val otherCharges: Long = 0L,
    val areaSqFt: Long = 600L,
    val furnishing: String = FurnishingType.SEMI_FURNISHED.name,
    val facilities: List<String> = emptyList(),
    val imageKey: String = "apartment",
    val virtualTourStops: List<String> = emptyList(),
    val ownerLanguages: List<String> = listOf("en"),
    val listingStatus: String = ListingStatus.AVAILABLE.name,
    val verifiedStatus: String = VerifiedStatus.PENDING_REVIEW.name,
    val reportCount: Long = 0L,
    @ServerTimestamp val lastConfirmedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val previewCatalog: Boolean = false
) {
    val monthlyTotal: Long get() = monthlyRent + maintenanceMonthly
    val initialMoveInCost: Long get() = monthlyRent + advanceAmount + maintenanceMonthly + otherCharges
}

@Keep
@IgnoreExtraProperties
data class PropertyEnquiry(
    @DocumentId val id: String = "",
    val propertyId: String = "",
    val propertyTitle: String = "",
    val tenantId: String = "",
    val tenantName: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val participantUids: List<String> = emptyList(),
    val enquiryStatus: String = EnquiryStatus.OPEN.name,
    val visitDateMillis: Long? = null,
    val visitNote: String = "",
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EnquiryMessage(
    @DocumentId val id: String = "",
    val enquiryId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val originalText: String = "",
    val originalLang: String = "en",
    val translatedText: String = "",
    val targetLang: String = "ta",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AiSearchRecommendation(
    val summary: String,
    val recommendedIds: List<String>,
    val suggestedMaxBudget: Long?,
    val suggestedBhk: Long?,
    val alternativeNeighborhoodTip: String
)

data class TranslationResult(
    val originalText: String,
    val sourceLanguage: String,
    val translatedText: String,
    val targetLanguage: String,
    val pronunciationHint: String
)

data class VoiceChatTurn(
    val id: String,
    val speakerLabel: String,
    val originalText: String,
    val originalLang: SupportedLanguage,
    val translatedText: String,
    val targetLang: SupportedLanguage,
    val pronunciationHint: String = "",
    val outgoing: Boolean = true
)

data class AssistantMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val streaming: Boolean = false
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

val ALL_FACILITIES = listOf(
    "Covered Parking",
    "24x7 Water",
    "Power Backup",
    "Lift",
    "Wi-Fi Ready",
    "Security",
    "Gym",
    "Pet Friendly",
    "AC",
    "Modular Kitchen",
    "Balcony",
    "EV Charging"
)

fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2).pow(2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

fun formatInr(amount: Long): String {
    val s = amount.toString()
    if (s.length <= 3) return "₹$s"
    val last3 = s.takeLast(3)
    var rest = s.dropLast(3)
    val sb = StringBuilder()
    while (rest.length > 2) {
        sb.insert(0, "," + rest.takeLast(2))
        rest = rest.dropLast(2)
    }
    if (rest.isNotEmpty()) sb.insert(0, rest)
    return "₹$sb,$last3"
}

/**
 * Nearby showcase preview properties centered around the user's current coordinates
 * (defaulting to Chennai / Anna Nagar when GPS hasn't resolved yet) so the map,
 * virtual tour, and cost comparator are immediately explorable while clearly flagged
 * as preview entries alongside live Firestore listings.
 */
fun buildShowcaseProperties(baseLat: Double, baseLng: Double): List<RentalProperty> {
    val now = Timestamp.now()
    return listOf(
        RentalProperty(
            id = "showcase_villa_01",
            ownerId = "showcase_owner_karthik",
            ownerDisplayName = "Karthik Sundaram",
            title = "Teak Courtyard Garden Villa",
            description = "Sunlit minimalist courtyard house with cross-ventilation, dedicated borewell + metro water, shaded car porch, and quiet tree-lined lane close to the metro station.",
            locality = "Anna Nagar East",
            city = "Chennai",
            latitude = baseLat + 0.006,
            longitude = baseLng + 0.005,
            bhk = 3L,
            propertyType = PropertyType.VILLA.name,
            monthlyRent = 42000L,
            advanceAmount = 200000L,
            maintenanceMonthly = 2500L,
            otherCharges = 1500L,
            areaSqFt = 1850L,
            furnishing = FurnishingType.SEMI_FURNISHED.name,
            facilities = listOf("Covered Parking", "24x7 Water", "Power Backup", "Modular Kitchen", "Pet Friendly", "Balcony"),
            imageKey = "villa",
            virtualTourStops = listOf("Courtyard Living", "Teak Veranda", "Master Suite", "Modular Kitchen"),
            ownerLanguages = listOf("ta", "en"),
            listingStatus = ListingStatus.AVAILABLE.name,
            verifiedStatus = VerifiedStatus.OWNER_SELF_VERIFIED.name,
            reportCount = 0L,
            lastConfirmedAt = now,
            createdAt = now,
            updatedAt = now,
            previewCatalog = true
        ),
        RentalProperty(
            id = "showcase_apt_02",
            ownerId = "showcase_owner_ananya",
            ownerDisplayName = "Ananya Krishnan",
            title = "Canopy Balcony 2BHK Flat",
            description = "Bright corner 2BHK apartment overlooking mature rain trees. Includes covered two-wheeler & car slot, Cauvery/metro water line, lift backup, and gated security.",
            locality = "Kilpauk Garden",
            city = "Chennai",
            latitude = baseLat - 0.011,
            longitude = baseLng + 0.014,
            bhk = 2L,
            propertyType = PropertyType.APARTMENT.name,
            monthlyRent = 24000L,
            advanceAmount = 100000L,
            maintenanceMonthly = 2000L,
            otherCharges = 0L,
            areaSqFt = 1120L,
            furnishing = FurnishingType.SEMI_FURNISHED.name,
            facilities = listOf("Covered Parking", "24x7 Water", "Lift", "Security", "Balcony", "Power Backup"),
            imageKey = "apartment",
            virtualTourStops = listOf("Sunlit Living", "Tree-View Balcony", "Primary Bedroom", "Kitchen"),
            ownerLanguages = listOf("en", "ta", "hi"),
            listingStatus = ListingStatus.AVAILABLE.name,
            verifiedStatus = VerifiedStatus.OWNER_SELF_VERIFIED.name,
            reportCount = 0L,
            lastConfirmedAt = now,
            createdAt = now,
            updatedAt = now,
            previewCatalog = true
        ),
        RentalProperty(
            id = "showcase_studio_03",
            ownerId = "showcase_owner_rohan",
            ownerDisplayName = "Rohan Deshmukh",
            title = "Arched Loft Designer Studio",
            description = "Airy furnished 1BHK loft ideal for solo professionals or couples. Features island kitchen, inverter AC, high-speed fiber port, and walkable cafes.",
            locality = "Nungambakkam",
            city = "Chennai",
            latitude = baseLat + 0.025,
            longitude = baseLng - 0.018,
            bhk = 1L,
            propertyType = PropertyType.STUDIO.name,
            monthlyRent = 17500L,
            advanceAmount = 60000L,
            maintenanceMonthly = 1200L,
            otherCharges = 500L,
            areaSqFt = 640L,
            furnishing = FurnishingType.FURNISHED.name,
            facilities = listOf("Wi-Fi Ready", "AC", "24x7 Water", "Security", "Modular Kitchen"),
            imageKey = "studio",
            virtualTourStops = listOf("Loft Living", "Kitchen Island", "Arched Alcove", "Window Nook"),
            ownerLanguages = listOf("hi", "en"),
            listingStatus = ListingStatus.AVAILABLE.name,
            verifiedStatus = VerifiedStatus.OWNER_SELF_VERIFIED.name,
            reportCount = 0L,
            lastConfirmedAt = now,
            createdAt = now,
            updatedAt = now,
            previewCatalog = true
        ),
        RentalProperty(
            id = "showcase_duplex_04",
            ownerId = "showcase_owner_meera",
            ownerDisplayName = "Meera Rajagopal",
            title = "Timber Louver 3BHK Duplex",
            description = "Spacious independent duplex residence with dual covered EV parking, private front lawn, rainwater harvesting, and solar water heater.",
            locality = "Adyar",
            city = "Chennai",
            latitude = baseLat - 0.048,
            longitude = baseLng + 0.036,
            bhk = 3L,
            propertyType = PropertyType.DUPLEX.name,
            monthlyRent = 36000L,
            advanceAmount = 150000L,
            maintenanceMonthly = 1500L,
            otherCharges = 1000L,
            areaSqFt = 1690L,
            furnishing = FurnishingType.SEMI_FURNISHED.name,
            facilities = listOf("Covered Parking", "EV Charging", "24x7 Water", "Power Backup", "Pet Friendly", "Balcony"),
            imageKey = "duplex",
            virtualTourStops = listOf("Front Facade", "Car Porch", "Upper Lounge", "Garden Gate"),
            ownerLanguages = listOf("ta", "en", "ml"),
            listingStatus = ListingStatus.AVAILABLE.name,
            verifiedStatus = VerifiedStatus.OWNER_SELF_VERIFIED.name,
            reportCount = 0L,
            lastConfirmedAt = now,
            createdAt = now,
            updatedAt = now,
            previewCatalog = true
        )
    )
}
