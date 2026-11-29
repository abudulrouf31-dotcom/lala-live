package com.example.data

import androidx.annotation.Keep
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

const val OFFICIAL_CEO_CONTACT_EMAIL = "abudulrouf31@gmail.com"
const val OFFICIAL_COMPANY_NAME = "Lala Live Entertainment"
const val DEFAULT_POLICY_UPDATED_LABEL = "November, 2026"

/**
 * CEO-managed Legal Policy configuration stored in Firestore at `/legalPolicies/current`.
 * Publicly readable via single-document `get` so the Login Screen, User Agreement dialog,
 * full-screen Policy Reader, and Settings immediately reflect any updates published from the CEO Panel.
 */
@Keep
@IgnoreExtraProperties
data class LegalPolicyConfig(
    val policyVersion: String = CURRENT_POLICY_VERSION,
    val lastUpdatedLabel: String = DEFAULT_POLICY_UPDATED_LABEL,
    val companyName: String = OFFICIAL_COMPANY_NAME,
    val contactEmail: String = OFFICIAL_CEO_CONTACT_EMAIL,
    val termsTitle: String = "Lala Live Terms of Service",
    val termsBody: String = DefaultLegalPolicies.defaultTermsOfService(
        companyName = OFFICIAL_COMPANY_NAME,
        contactEmail = OFFICIAL_CEO_CONTACT_EMAIL
    ),
    val privacyTitle: String = "Privacy Protection Summary",
    val privacyBody: String = DefaultLegalPolicies.defaultPrivacyPolicy(
        companyName = OFFICIAL_COMPANY_NAME,
        contactEmail = OFFICIAL_CEO_CONTACT_EMAIL
    ),
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DefaultLegalPolicies {
    fun create(
        companyName: String = OFFICIAL_COMPANY_NAME,
        contactEmail: String = OFFICIAL_CEO_CONTACT_EMAIL,
        policyVersion: String = CURRENT_POLICY_VERSION,
        lastUpdatedLabel: String = DEFAULT_POLICY_UPDATED_LABEL
    ): LegalPolicyConfig = LegalPolicyConfig(
        policyVersion = policyVersion,
        lastUpdatedLabel = lastUpdatedLabel,
        companyName = companyName,
        contactEmail = contactEmail,
        termsTitle = "Lala Live Terms of Service",
        termsBody = defaultTermsOfService(companyName, contactEmail),
        privacyTitle = "Privacy Protection Summary",
        privacyBody = defaultPrivacyPolicy(companyName, contactEmail)
    )

    fun defaultPrivacyPolicy(
        companyName: String = OFFICIAL_COMPANY_NAME,
        contactEmail: String = OFFICIAL_CEO_CONTACT_EMAIL
    ): String = """
1. Lala Live Privacy Protection Summary

Thank you for using our products and services! We respect your concerns about privacy and appreciate your trust and confidence in us. Here is a summary of the information contained in this privacy policy. This summary is designed to help you navigate the Lala Live Privacy Policy clearly and transparently in compliance with Google Play Developer Program Policies.

1.1 What information do you need to provide to Lala Live?

If you register an account to use Lala Live, we collect essential account setup information so we can create your unique Lala ID and keep your account secure (for example, your sign-in provider identifier from Google, Facebook, Instagram, or TikTok, or your verified phone number or email address, along with your chosen display nickname and country region). You may optionally add a profile photo, cover banner, or bio. When you use community features inside Lala Live (such as Live Rooms, Voice Parties, Square posts, Direct Messages, or Gift Center), we process the content and transaction metadata required to deliver those real-time features.

1.2 How will we use your information?

We use your information strictly to operate, secure, and improve Lala Live:
• Account creation, unique Lala ID assignment, and multi-device cloud synchronization via Firebase.
• Delivering live video broadcasts, multi-seat voice party rooms, 1-to-1 calls, and private messaging.
• Recording accurate Coin balances, Gift transactions, VIP privileges, Host earnings, and Agency commissions.
• Protecting community safety, verifying 18+ eligibility, preventing fraud, and responding to Help Center tickets.

1.3 Device Permissions & Google Play Data Safety

Lala Live follows strict least-privilege permission practices:
• Camera & Microphone: Requested only at runtime when you start a live broadcast, join a voice party seat, or place an audio/video call.
• Photos & Media: Profile pictures and Square uploads use the zero-permission Android Photo Picker. We never request broad storage access permissions.
• Notifications: Used only with your permission to deliver live alerts, messages, and account security notices.

1.4 Where do we process your data?

Our cloud backend and Firestore databases operate on secure Google Cloud / Firebase infrastructure with encryption in transit (TLS) and at rest. Rigorous zero-trust security rules and role-based internal access controls strictly limit administrative access to authorized personnel under audited oversight.

1.5 How long will we keep your data & Your Privacy Rights?

The retention period depends on the type of record. For example, authentication and security logs are retained for up to 90 days. If you contact us to delete your Lala Live account, we will verify ownership and permanently delete your personal information within 60 days of receiving your request, except where financial or legal compliance records must be retained by law.

How do I exercise my rights over my data?
Depending on where you live, you have the right to access your data, correct inaccurate profile details, restrict or object to processing, export a copy of your information, or request complete account deletion.

1.6 How can we inform you of changes & Contact Information?

If there are any significant changes to this Privacy Policy, we will publish the updated version directly in the Lala Live app and notify users before the changes take effect.

Data Controller: $companyName
Data Protection Officer & Official Support:
E-mail: $contactEmail

2. Lala Live Full Privacy Policy

2.1 Brief Introduction

Welcome to Lala Live. Using the Lala Live mobile application and official services operated by $companyName involves processing limited personal information. This Privacy Policy explains when, how, and why we collect and safeguard your data, and sets out the controls available to you.

2.2 Categories of Recipients & Legal Disclosures

We do not sell your personal information to third parties. Information is shared only in the following strictly bounded cases:
• Government, public sector, regulatory, judicial, and law enforcement agencies: Where required by applicable law, court order, subpoena, or to protect user safety and prevent fraud, disclosure is restricted to requesters with valid legal jurisdiction.
• Affiliated operations & corporate restructuring: If $companyName undergoes internal restructuring or asset transfer, your information will be transferred under equivalent privacy protections so you can continue using Lala Live uninterrupted.
• Essential service providers: Trusted infrastructure providers (such as Google Firebase for authentication, real-time database sync, and SMS/email verification) bound by strict confidentiality obligations.

2.3 Children's Privacy & 18+ Age Requirement

Lala Live is strictly intended for adults aged 18 years and older (or the age of majority in your jurisdiction). We do not knowingly collect personal information from anyone under 18. If we discover an underage account, we will immediately suspend the account and delete associated personal data. To report a concern, contact $contactEmail.

2.4 Governing Language

This Policy is written in English. In the event of any ambiguity or conflict between the English version and any translated version, the English version shall prevail.

2.5 Destruction of Personal Information

When personal information is no longer necessary for the purpose for which it was collected or upon verified account deletion, we securely destroy or anonymize it (unless retention is required by law). Inactive accounts with zero pending financial obligations may be scheduled for automated deletion after 180 days of inactivity following advance notice. Personal information destruction is supervised by our Data Protection Officer ($contactEmail) in accordance with our data retention standards.
    """.trimIndent()

    fun defaultTermsOfService(
        companyName: String = OFFICIAL_COMPANY_NAME,
        contactEmail: String = OFFICIAL_CEO_CONTACT_EMAIL
    ): String = """
1. Acceptance of Terms & 18+ Eligibility

Welcome to Lala Live, operated by $companyName. By creating an account, accessing, or using Lala Live, you confirm that you are at least 18 years old (or the age of legal majority in your jurisdiction) and agree to be bound by these Terms of Service, our Privacy Policy, and our Community Safety Guidelines. If you do not agree, you must not register or use the platform.

2. Account Registration, Security & Unique Lala ID

• You may create an account using Google, Facebook, Instagram, TikTok, verified Phone OTP, or Email verification.
• Each account receives a unique Lala ID. You are responsible for safeguarding your login credentials and all activity conducted under your account.
• Account sharing, impersonation, unauthorized automation, or creating duplicate accounts to evade moderation bans is strictly prohibited.

3. Live Broadcasting, Voice Parties & User-Generated Content (UGC) Safety

In full compliance with Google Play User-Generated Content policies, Lala Live maintains a zero-tolerance policy against:
• Child Sexual Abuse Material (CSAM) or any exploitation or endangerment of minors.
• Sexually explicit nudity, adult pornography, or graphic violence during live video/audio broadcasts or Square posts.
• Harassment, hate speech, threats, bullying, doxxing, or illegal activities.
• Spam, phishing links, scams, or unauthorized off-platform financial solicitation.

Users can immediately block abusive accounts and submit in-app Safety Reports at any time. Authorized moderators and the CEO Super Admin reserve the right to mute microphones, remove content, kick participants, suspend live rooms, or permanently ban violating accounts without prior notice.

4. Virtual Economy: Coins, Gifts, VIP & Rewards

• Lala Live offers virtual Coins, animated Gifts, VIP privileges, and profile decorations for in-app entertainment only.
• Virtual Coins have no monetary value outside Lala Live and are non-transferable except through official platform features.
• Authorized Official Coin Sellers are clearly badged in the official Coin Seller Registry. Off-platform coin trading, unauthorized third-party top-ups, or fraudulent payment chargebacks will result in balance reversal and permanent account termination.
• Gift rewards, Host points, and Agency commissions are calculated transparently according to the active platform revenue split published in Lala Live.

5. Hosts, Agencies & Official Coin Sellers

• Hosts and Agency Owners must comply with target verification, honest broadcasting standards, and commission rules.
• Artificial gifting loops, self-gifting manipulation, or unauthorized cash-rebate schemes are strictly prohibited and will forfeit pending rewards.
• Withdrawals are subject to identity verification, minimum point thresholds, and anti-fraud review.

6. Intellectual Property & Content License

All Lala Live branding, logos, software, gift artwork, and interface designs are the exclusive property of $companyName. You retain ownership of original photos, videos, and streams you publish, while granting Lala Live a worldwide, non-exclusive, royalty-free license to host, display, and transmit your content within the platform to operate the service.

7. Termination, Appeals & Policy Updates

We may suspend or terminate access if you breach these Terms or create risk for the community. If you believe an action was taken in error, you may submit an appeal via Help Center or by emailing $contactEmail. We may update these Terms from time to time; updated versions take effect upon publication inside Lala Live.

8. Official Legal Contact

Operator: $companyName
Official Support & Legal Notices: $contactEmail
    """.trimIndent()
}

class LegalPolicyRepository(
    private val db: FirebaseFirestore
) {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun observeLegalPolicies(): Flow<LegalPolicyConfig> = callbackFlow {
        val docRef = db.collection("legalPolicies").document("current")
        val listener = docRef.addSnapshotListener(MetadataChanges.EXCLUDE) { snap, err ->
            if (err != null) {
                trySend(DefaultLegalPolicies.create())
                return@addSnapshotListener
            }
            val parsed = snap?.toObject(LegalPolicyConfig::class.java, estimate)
            if (parsed != null && parsed.termsBody.isNotBlank() && parsed.privacyBody.isNotBlank()) {
                trySend(parsed)
            } else {
                trySend(DefaultLegalPolicies.create())
            }
        }
        awaitClose { listener.remove() }
    }

    suspend fun saveLegalPolicies(
        actorUid: String,
        actorName: String,
        config: LegalPolicyConfig
    ): Result<Unit> = try {
        val cleanCompany = config.companyName.trim().ifBlank { OFFICIAL_COMPANY_NAME }.take(100)
        val cleanEmail = config.contactEmail.trim().ifBlank { OFFICIAL_CEO_CONTACT_EMAIL }.take(120)
        val cleanVersion = config.policyVersion.trim().ifBlank { CURRENT_POLICY_VERSION }.take(40)
        val cleanUpdatedLabel = config.lastUpdatedLabel.trim().ifBlank { DEFAULT_POLICY_UPDATED_LABEL }.take(60)
        val cleanTermsTitle = config.termsTitle.trim().ifBlank { "Lala Live Terms of Service" }.take(120)
        val cleanTermsBody = config.termsBody.trim()
            .ifBlank { DefaultLegalPolicies.defaultTermsOfService(cleanCompany, cleanEmail) }
            .take(25000)
        val cleanPrivacyTitle = config.privacyTitle.trim().ifBlank { "Privacy Protection Summary" }.take(120)
        val cleanPrivacyBody = config.privacyBody.trim()
            .ifBlank { DefaultLegalPolicies.defaultPrivacyPolicy(cleanCompany, cleanEmail) }
            .take(25000)

        db.collection("legalPolicies").document("current").set(
            mapOf(
                "policyVersion" to cleanVersion,
                "lastUpdatedLabel" to cleanUpdatedLabel,
                "companyName" to cleanCompany,
                "contactEmail" to cleanEmail,
                "termsTitle" to cleanTermsTitle,
                "termsBody" to cleanTermsBody,
                "privacyTitle" to cleanPrivacyTitle,
                "privacyBody" to cleanPrivacyBody,
                "updatedByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // Record immutable CEO audit trail
        runCatching {
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to actorName.ifBlank { "CEO" }.take(60),
                    "actorRole" to "ceo",
                    "actionType" to "legal_policy_update",
                    "targetId" to "current",
                    "summary" to "Published Lala Live Legal Policies v$cleanVersion ($cleanUpdatedLabel) • Contact: $cleanEmail",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "legalPolicies/current")
        Result.failure(e)
    }
}
