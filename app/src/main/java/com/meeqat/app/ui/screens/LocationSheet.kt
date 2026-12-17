package com.meeqat.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meeqat.app.R
import com.meeqat.app.data.location.OfflineCity
import com.meeqat.app.domain.model.LocationConfig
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
) {
    var query by remember { mutableStateOf("") }
    var coordError by remember { mutableStateOf(false) }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) {
            onUseCurrentGps()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.location), style = MeeqatTypography.displaySerif, fontSize = 34.sp, color = IvoryText)
                Text(
                    text = "Current: ${currentLocation.name} (${"%.2f".format(currentLocation.latitude)}, ${"%.2f".format(currentLocation.longitude)})",
                    style = MeeqatTypography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = ChampagneGold,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = IvoryText)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianElevated)
                .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(16.dp))
            Text(
                text = "100% Offline: Searches 34,295 bundled cities & on-device GPS with zero network or Google Location calls.",
                style = MeeqatTypography.labelSmall,
                color = MutedIvory,
            )
        }

        Button(
            onClick = {
                locPermLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                )
            },
            enabled = !isLocating,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianDeep),
        ) {
            if (isLocating) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianDeep, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Acquiring on-device GPS…", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Use Current Location (On-Device GPS)", fontWeight = FontWeight.Bold)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { text ->
                query = text
                coordError = false
                onSearchQuery(text)
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ChampagneGold) },
            placeholder = { Text("Search city or enter lat, lon (e.g. 21.42, 39.82)") },
            singleLine = true,
            isError = coordError,
            modifier = Modifier.fillMaxWidth(),
        )

        if (query.contains(",")) {
            Button(
                onClick = {
                    val ok = onSubmitCoordinates(query)
                    if (ok) onClose() else coordError = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated, contentColor = ChampagneGold),
            ) {
                Text("Use Exact Coordinates: $query")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(cityResults, key = { it.id }) { city ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianCard)
                        .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectCity(city)
                            onClose()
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
}
