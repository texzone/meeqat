package com.meeqat.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.data.location.OfflineCity
import com.meeqat.app.domain.model.LocationConfig
import com.meeqat.app.locationLabel
import com.meeqat.app.ui.theme.ChampagneGold
import com.meeqat.app.ui.theme.IvoryText
import com.meeqat.app.ui.theme.MeeqatTypography
import com.meeqat.app.ui.theme.MutedIvory
import com.meeqat.app.ui.theme.ObsidianCard
import com.meeqat.app.ui.theme.ObsidianDeep
import com.meeqat.app.ui.theme.ObsidianElevated
import com.meeqat.app.ui.theme.SubtleBorder

@Composable
fun LocationScreen(
    currentLocation: LocationConfig,
    cityResults: List<OfflineCity>,
    isLocating: Boolean,
    onSearchQuery: (String) -> Unit,
    onSelectCity: (OfflineCity) -> Unit,
    onSubmitCoordinates: (String) -> Boolean,
    onUseCurrentGps: () -> Unit,
    onClose: () -> Unit,
    isSetup: Boolean = false,
    homePicker: Boolean = false,
    homeBase: LocationConfig? = null,
    onUsePrayerLocation: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var coordError by rememberSaveable { mutableStateOf(false) }

    var requested by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        denied = result.values.none { it }
        if (!denied) {
            onUseCurrentGps()
        }
    }

    fun requestLocation() {
        requested = true
        locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    LaunchedEffect(Unit) { onSearchQuery(query) }
    LaunchedEffect(isSetup) {
        if (isSetup && !requested && !isLocating) requestLocation()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianDeep).navigationBarsPadding().imePadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (homePicker) R.string.home_base else R.string.location), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
                    Text(
                        text = when {
                            homePicker -> homeBase?.let { LocalContext.current.locationLabel(it) } ?: stringResource(R.string.set_home)
                            isSetup -> stringResource(R.string.location_keep, LocalContext.current.locationLabel(currentLocation))
                            else -> "${LocalContext.current.locationLabel(currentLocation)} (${"%.2f".format(currentLocation.latitude)}, ${"%.2f".format(currentLocation.longitude)})"
                        },
                        style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = ChampagneGold,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), tint = IvoryText)
                }
            }
        }
        item {
            Text(
                text = stringResource(when {
                    homePicker -> R.string.home_help
                    denied -> R.string.location_denied
                    else -> R.string.location_help
                }),
                style = MeeqatTypography.bodyMedium,
                color = MutedIvory,
            )
        }
        item {
            Button(
                onClick = if (homePicker) onUsePrayerLocation else ::requestLocation,
                enabled = !isLocating,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
            ) {
                if (isLocating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianDeep, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.finding), fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (homePicker) stringResource(R.string.home_use, LocalContext.current.locationLabel(currentLocation))
                        else stringResource(R.string.use_location), fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { text ->
                    query = text
                    coordError = false
                    onSearchQuery(text)
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ChampagneGold) },
                placeholder = { Text(stringResource(R.string.city_search)) },
                singleLine = true,
                isError = coordError,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.contains(",")) {
            item {
                Button(
                    onClick = {
                        val ok = onSubmitCoordinates(query)
                        if (!ok) coordError = true else if (!isSetup) onClose()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated, contentColor = ChampagneGold),
                ) {
                    Text(stringResource(R.string.use_coords))
                }
            }
        }
        items(cityResults, key = { it.id }) { city ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCard)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectCity(city)
                        if (!isSetup) onClose()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(city.displayName, style = MeeqatTypography.titleMedium, color = IvoryText)
                    Text(
                        text = "${city.timeZoneId} · ${"%.2f".format(city.latitude)}, ${"%.2f".format(city.longitude)}",
                        style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MutedIvory,
                    )
                }
                Text(city.countryCode, style = MeeqatTypography.labelLarge, color = ChampagneGold)
            }
        }
    }
}
