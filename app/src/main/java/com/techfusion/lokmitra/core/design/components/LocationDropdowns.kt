package com.techfusion.lokmitra.core.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.common.IndiaLocations

/**
 * Cascading State/UT and District dropdown selectors using Material 3 [ExposedDropdownMenuBox].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StateDistrictDropdownPair(
    selectedState: String,
    selectedDistrict: String,
    onStateSelected: (String) -> Unit,
    onDistrictSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var stateExpanded by remember { mutableStateOf(false) }
    var districtExpanded by remember { mutableStateOf(false) }

    val districts = remember(selectedState) {
        IndiaLocations.districtsFor(selectedState)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExposedDropdownMenuBox(
            expanded = stateExpanded,
            onExpandedChange = { stateExpanded = !stateExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = selectedState,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.profile_field_state)) },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = stateExpanded)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                singleLine = true,
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = stateExpanded,
                onDismissRequest = { stateExpanded = false },
                modifier = Modifier.heightIn(max = 280.dp)
            ) {
                IndiaLocations.states.forEach { stateName ->
                    DropdownMenuItem(
                        text = { Text(stateName) },
                        onClick = {
                            onStateSelected(stateName)
                            val newDistricts = IndiaLocations.districtsFor(stateName)
                            if (selectedDistrict !in newDistricts) {
                                onDistrictSelected(newDistricts.first())
                            }
                            stateExpanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = districtExpanded,
            onExpandedChange = { districtExpanded = !districtExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = selectedDistrict,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.profile_field_district)) },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = districtExpanded)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                singleLine = true,
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = districtExpanded,
                onDismissRequest = { districtExpanded = false },
                modifier = Modifier.heightIn(max = 260.dp)
            ) {
                districts.forEach { districtName ->
                    DropdownMenuItem(
                        text = { Text(districtName) },
                        onClick = {
                            onDistrictSelected(districtName)
                            districtExpanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }
    }
}
