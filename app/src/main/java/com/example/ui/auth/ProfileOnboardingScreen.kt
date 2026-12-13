package com.example.ui.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CountryCatalog
import com.example.data.CountryInfo

/**
 * First-time Gmail Sign-Up Profile Setup Screen:
 * Allows every newly created user to pick their Profile Picture (zero-permission Photo Picker),
 * set their Display Name, and select their Country before entering LALA LIVE.
 */
@Composable
fun ProfileOnboardingScreen(
    initialDisplayName: String,
    initialCountryCode: String,
    initialAvatarUri: String?,
    isSaving: Boolean,
    onCompleteSetup: (
        displayName: String,
        countryCode: String,
        countryName: String,
        pickedAvatarUri: Uri?
    ) -> Unit
) {
    val defaultCountry = remember(initialCountryCode) {
        CountryCatalog.findByCodeOrName(initialCountryCode)
            ?: CountryCatalog.findByCodeOrName("PK")
            ?: CountryCatalog.allCountries.first()
    }
    var displayName by remember(initialDisplayName) {
        mutableStateOf(
            if (initialDisplayName.startsWith("Creator ", ignoreCase = true)) "" else initialDisplayName
        )
    }
    var selectedCountry by remember(defaultCountry) { mutableStateOf(defaultCountry) }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var countrySearch by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedAvatarUri = uri
        }
    }

    val gold = Color(0xFFFFCA4B)
    val royal = Color(0xFF7B2FFF)
    val bgTop = Color(0xFF0E081F)
    val bgBottom = Color(0xFF1A0F33)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("profile_onboarding_screen"),
        contentAlignment = Alignment.Center
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = gold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, gold.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "WELCOME TO LALA LIVE",
                            color = gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = "Complete Your Profile",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Add your profile photo, display name, and country so friends can find and message you.",
                        color = Color(0xFFC5BCE0),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Profile Picture Picker
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(royal.copy(alpha = 0.35f), gold.copy(alpha = 0.30f))
                                )
                            )
                            .border(
                                width = 2.5.dp,
                                brush = Brush.linearGradient(listOf(gold, Color(0xFFD946EF))),
                                shape = CircleShape
                            )
                            .clickable(enabled = !isSaving) {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("onboarding_pick_avatar_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        val previewModel: Any? = pickedAvatarUri ?: initialAvatarUri?.takeIf { it.isNotBlank() }
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = "Profile photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Select profile photo",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(50.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(gold)
                                .border(2.dp, bgTop, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Upload photo",
                                tint = Color(0xFF1A1002),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = if (pickedAvatarUri != null) "Photo selected • Tap to change" else "Tap to choose Profile Picture",
                        color = gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Form Card (Display Name + Country Selector)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF1C1335),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Display Name",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = {
                                displayName = it.take(40)
                                validationError = null
                            },
                            placeholder = { Text("Enter your name", color = Color(0xFF8E84B3)) },
                            singleLine = true,
                            enabled = !isSaving,
                            leadingIcon = {
                                Icon(Icons.Default.Person, contentDescription = null, tint = gold)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = gold,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                cursorColor = gold
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_display_name_input")
                        )

                        Text(
                            text = "Country / Region",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF261A46),
                            border = BorderStroke(1.dp, gold.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable(enabled = !isSaving) { showCountryPicker = true }
                                .testTag("onboarding_country_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(text = selectedCountry.flag, fontSize = 22.sp)
                                    Column {
                                        Text(
                                            text = selectedCountry.name,
                                            color = Color.White,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = selectedCountry.isoCode,
                                            color = Color(0xFFAFA5CF),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = "Choose country",
                                    tint = gold
                                )
                            }
                        }

                        if (!validationError.isNullOrBlank()) {
                            Text(
                                text = validationError!!,
                                color = Color(0xFFFF6B8B),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Continue Button
            item {
                Button(
                    onClick = {
                        val trimmed = displayName.trim()
                        if (trimmed.length < 2) {
                            validationError = "Please enter your name (at least 2 characters)."
                            return@Button
                        }
                        onCompleteSetup(
                            trimmed,
                            selectedCountry.isoCode,
                            selectedCountry.name,
                            pickedAvatarUri
                        )
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = gold,
                        contentColor = Color(0xFF1A1002)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_complete_btn")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color(0xFF1A1002),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Saving Profile...", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    } else {
                        Text("Continue to LALA LIVE", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                    }
                }
            }
        }
    }

    if (showCountryPicker) {
        val filtered: List<CountryInfo> = remember(countrySearch) {
            val q = countrySearch.trim().lowercase()
            if (q.isBlank()) CountryCatalog.allCountries
            else CountryCatalog.allCountries.filter {
                it.name.lowercase().contains(q) || it.isoCode.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showCountryPicker = false },
            title = { Text("Select Country", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = countrySearch,
                        onValueChange = { countrySearch = it },
                        placeholder = { Text("Search country...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.isoCode }) { c ->
                            val isSelected = c.isoCode == selectedCountry.isoCode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        selectedCountry = c
                                        showCountryPicker = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(text = c.flag, fontSize = 20.sp)
                                    Text(
                                        text = c.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCountryPicker = false }) { Text("Close") }
            }
        )
    }
}
