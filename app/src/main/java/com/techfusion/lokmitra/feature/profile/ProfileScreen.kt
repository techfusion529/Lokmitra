package com.techfusion.lokmitra.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.techfusion.lokmitra.core.design.components.LanguagePickerBottomSheet
import com.techfusion.lokmitra.feature.voice.DictateMicButton
import androidx.compose.foundation.BorderStroke
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.rememberSarvamScriptText
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LanguageSelectorPill
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.StateDistrictDropdownPair
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.domain.model.ThemePreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRoute(
    onSignedOut: () -> Unit,
    onConnectDigiLocker: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showEditSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshDigiLockerStatus()
    }

    LaunchedEffect(uiState.isSignedOut) {
        if (uiState.isSignedOut) onSignedOut()
    }

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.profile_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            val profile = uiState.profile
            val activeLang = uiState.preferences.preferredLanguage
            if (profile != null) {
                val localizedName = rememberSarvamScriptText(profile.displayName, activeLang)
                val localizedLocation = rememberSarvamScriptText("${profile.district}, ${profile.state}", activeLang)
                LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val avatarBitmap = remember(profile.photoDataUrl) {
                            val raw = profile.photoDataUrl?.trim().orEmpty()
                            if (raw.contains("base64,")) {
                                runCatching {
                                    val b64 = raw.substringAfter("base64,")
                                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                }.getOrNull()
                            } else null
                        }
                        if (avatarBitmap != null) {
                            Image(
                                bitmap = avatarBitmap,
                                contentDescription = profile.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFFFF9933), Color(0xFF1D4ED8), Color(0xFF138808))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = profile.displayName.take(2).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(localizedName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                localizedLocation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            profile.email?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(text = stringResource(R.string.profile_auth_firebase), tone = BadgeTone.VERIFIED)
                        if (uiState.isFirebaseSynced) {
                            Icon(Icons.Outlined.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.profile_sync_cloud), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.profile_personal_details_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    val ageText = profile.computedAge?.let { stringResource(R.string.profile_age_years, it) }
                    val dobDisplay = listOfNotNull(ageText, profile.dateOfBirth?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    val localizedFather = profile.fatherName?.takeIf { it.isNotBlank() }?.let { rememberSarvamScriptText(it, activeLang) }
                    val localizedState = profile.state.takeIf { it.isNotBlank() }?.let { rememberSarvamScriptText(it, activeLang) }
                    ProfileDetailRow(stringResource(R.string.profile_field_age_dob), dobDisplay.ifBlank { stringResource(R.string.profile_not_set) })
                    ProfileDetailRow(stringResource(R.string.profile_field_gender), genderLabel(profile.gender))
                    ProfileDetailRow(stringResource(R.string.profile_field_father_name), localizedFather ?: stringResource(R.string.profile_not_set))
                    ProfileDetailRow(stringResource(R.string.profile_field_domicile_state), localizedState ?: stringResource(R.string.profile_not_set))
                    ProfileDetailRow(
                        stringResource(R.string.profile_field_employment),
                        employmentStatusLabel(profile.employmentStatus)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showEditSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.profile_edit))
                    }
                }
            }

            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(com.techfusion.lokmitra.R.drawable.ic_digilocker_logo),
                            contentDescription = "DigiLocker",
                            modifier = Modifier.size(34.dp)
                        )
                        Text(stringResource(com.techfusion.lokmitra.R.string.auth_digilocker_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (uiState.isDigiLockerConnected) {
                        StatusBadge(
                            text = stringResource(R.string.digilocker_status_connected),
                            tone = BadgeTone.VERIFIED
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        if (uiState.isDigiLockerConnected) R.string.digilocker_already_connected_body
                        else R.string.profile_digilocker_desc
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onConnectDigiLocker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(
                            if (uiState.isDigiLockerConnected) R.string.apps_cta_documents
                            else R.string.digilocker_connect_cta
                        )
                    )
                }
                if (!uiState.isDigiLockerConnected) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onConnectDigiLocker,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.upload_section_title))
                    }
                }
            }

            val isDarkProfile = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val tricolorBrush = Brush.linearGradient(
                listOf(Color(0xFFFF9933), Color(0xFF3B82F6), Color(0xFF22C55E))
            )
            var showLangPicker by rememberSaveable { mutableStateOf(false) }

            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tricolorBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BrightnessAuto,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        stringResource(R.string.profile_section_appearance),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { theme ->
                        val selected = uiState.preferences.themePreference == theme
                        val (themeLabelRes, themeIcon) = when (theme) {
                            ThemePreference.SYSTEM -> R.string.profile_theme_system to Icons.Outlined.BrightnessAuto
                            ThemePreference.LIGHT -> R.string.profile_theme_light to Icons.Outlined.LightMode
                            ThemePreference.DARK -> R.string.profile_theme_dark to Icons.Outlined.DarkMode
                        }
                        Surface(
                            onClick = { viewModel.selectTheme(theme) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                Color(0xFFFF9933).copy(alpha = if (isDarkProfile) 0.16f else 0.12f)
                            } else {
                                if (isDarkProfile) Color.White.copy(alpha = 0.05f) else Color(0xFFF1F5F9)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.6.dp else 1.dp,
                                brush = if (selected) tricolorBrush else Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.colorScheme.outlineVariant
                                    )
                                )
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = themeIcon,
                                    contentDescription = stringResource(themeLabelRes),
                                    tint = if (selected) Color(0xFFFF9933) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(themeLabelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            LokMitraCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { showLangPicker = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tricolorBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Language,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.profile_section_language_count),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${uiState.preferences.preferredLanguage.nativeName} · ${uiState.preferences.preferredLanguage.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF9933),
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            stringResource(R.string.profile_language_sarvam_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Choose language",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (showLangPicker) {
                LanguagePickerBottomSheet(
                    selectedLanguage = uiState.preferences.preferredLanguage,
                    onLanguageSelected = { lang ->
                        showLangPicker = false
                        viewModel.selectLanguage(lang)
                    },
                    onDismiss = { showLangPicker = false }
                )
            }

            OutlinedButton(
                onClick = viewModel::signOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.profile_logout), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showEditSheet && uiState.profile != null) {
        val current = uiState.profile!!
        var name by rememberSaveable { mutableStateOf(current.displayName) }
        var state by rememberSaveable { mutableStateOf(current.state) }
        var district by rememberSaveable { mutableStateOf(current.district) }
        var dob by rememberSaveable { mutableStateOf(current.dateOfBirth.orEmpty()) }
        var gender by rememberSaveable { mutableStateOf(current.gender.orEmpty()) }
        var fatherName by rememberSaveable { mutableStateOf(current.fatherName.orEmpty()) }
        var employmentStatus by rememberSaveable { mutableStateOf(current.employmentStatus.orEmpty()) }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.profile_edit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.profile_aadhaar_sync_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.profile_field_name)) },
                    trailingIcon = {
                        DictateMicButton(
                            contextType = "profile_name",
                            languageCode = "en-IN",
                            onResult = { name = it }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StateDistrictDropdownPair(
                    selectedState = state,
                    selectedDistrict = district,
                    onStateSelected = { state = it },
                    onDistrictSelected = { district = it }
                )
                OutlinedTextField(
                    value = dob,
                    onValueChange = { dob = it },
                    label = { Text(stringResource(R.string.profile_field_age_dob)) },
                    placeholder = { Text("DD-MM-YYYY") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fatherName,
                    onValueChange = { fatherName = it },
                    label = { Text(stringResource(R.string.profile_field_father_name)) },
                    trailingIcon = {
                        DictateMicButton(
                            contextType = "profile_name",
                            languageCode = "en-IN",
                            onResult = { fatherName = it }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.profile_field_gender), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Male" to R.string.gender_male,
                            "Female" to R.string.gender_female,
                            "Other" to R.string.gender_other
                        ).forEach { (option, labelRes) ->
                            FilterChip(
                                selected = gender.equals(option, ignoreCase = true),
                                onClick = { gender = option },
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.profile_field_employment), style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EMPLOYMENT_OPTIONS.forEach { (key, labelRes) ->
                            FilterChip(
                                selected = employmentStatus.equals(key, ignoreCase = true),
                                onClick = { employmentStatus = key },
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        viewModel.saveProfile(
                            displayName = name,
                            state = state,
                            district = district,
                            email = current.email,
                            dateOfBirth = dob.takeIf { it.isNotBlank() },
                            gender = gender.takeIf { it.isNotBlank() },
                            fatherName = fatherName.takeIf { it.isNotBlank() },
                            employmentStatus = employmentStatus.takeIf { it.isNotBlank() },
                            updateExtendedFields = true
                        )
                        showEditSheet = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.profile_save))
                }
            }
        }
    }
}

private val EMPLOYMENT_OPTIONS = listOf(
    "student" to R.string.emp_student,
    "employed" to R.string.emp_employed,
    "self_employed" to R.string.emp_self_employed,
    "unemployed" to R.string.emp_unemployed,
    "farmer" to R.string.emp_farmer,
    "homemaker" to R.string.emp_homemaker,
    "retired" to R.string.emp_retired
)

@Composable
private fun genderLabel(raw: String?): String = when (raw?.trim()?.lowercase()) {
    "male", "m" -> stringResource(R.string.gender_male)
    "female", "f" -> stringResource(R.string.gender_female)
    "other", "o", "t" -> stringResource(R.string.gender_other)
    null, "" -> stringResource(R.string.profile_not_set)
    else -> raw
}

@Composable
private fun employmentStatusLabel(raw: String?): String {
    val res = EMPLOYMENT_OPTIONS.firstOrNull { it.first.equals(raw, ignoreCase = true) }?.second
    return if (res != null) stringResource(res) else stringResource(R.string.profile_not_set)
}

@Composable
private fun ProfileDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}
