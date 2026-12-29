package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ImageUtils
import com.example.data.PresetImages
import com.example.data.Product
import com.example.data.StoreCategories
import com.example.ui.components.ProductImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditProductScreen(
    editingProduct: Product?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (
        editingProductId: String?,
        title: String,
        description: String,
        category: String,
        price: Long,
        mrp: Long,
        imageUrl: String,
        sizes: List<String>,
        stockCount: Long,
        rating: Double,
        active: Boolean,
        freeDelivery: Boolean,
    ) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(editingProduct) { mutableStateOf(editingProduct?.title ?: "") }
    var description by remember(editingProduct) { mutableStateOf(editingProduct?.description ?: "") }
    var category by remember(editingProduct) { mutableStateOf(editingProduct?.category ?: "Kurtis") }
    var priceText by remember(editingProduct) { mutableStateOf(editingProduct?.price?.toString() ?: "") }
    var mrpText by remember(editingProduct) { mutableStateOf(editingProduct?.mrp?.toString() ?: "") }
    var stockText by remember(editingProduct) { mutableStateOf(editingProduct?.stockCount?.toString() ?: "20") }
    var ratingText by remember(editingProduct) { mutableStateOf(editingProduct?.rating?.toString() ?: "4.5") }
    var imageUrl by remember(editingProduct) { mutableStateOf(editingProduct?.imageUrl ?: PresetImages.KURTI) }
    var customUrlInput by remember(editingProduct) {
        mutableStateOf(
            if (editingProduct?.imageUrl?.startsWith("http") == true) editingProduct.imageUrl else ""
        )
    }
    var sizesText by remember(editingProduct) {
        mutableStateOf(
            editingProduct?.sizes?.joinToString(", ")
                ?: StoreCategories.DEFAULT_SIZES["Kurtis"]?.joinToString(", ")
                ?: "S, M, L, XL"
        )
    }
    var freeDelivery by remember(editingProduct) { mutableStateOf(editingProduct?.freeDelivery ?: true) }
    var active by remember(editingProduct) { mutableStateOf(editingProduct?.active ?: true) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            errorMsg = null
            scope.launch {
                val res = ImageUtils.encodeUriToCompactDataUri(context, uri)
                isProcessingPhoto = false
                res.onSuccess { dataUri ->
                    imageUrl = dataUri
                    customUrlInput = ""
                }.onFailure { err ->
                    errorMsg = err.localizedMessage ?: "Failed to load selected photo."
                }
            }
        }
    }

    val priceLong = priceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val mrpLong = mrpText.filter { it.isDigit() }.toLongOrNull() ?: priceLong
    val discountPreview = if (mrpLong > priceLong && mrpLong > 0L) {
        (((mrpLong - priceLong) * 100.0) / mrpLong).toInt().coerceIn(0, 99)
    } else 0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingProduct == null) "Add New Product" else "Edit Product",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("add_product_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        enabled = !isBusy && !isProcessingPhoto,
                        onClick = {
                            val parsedPrice = priceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                            val parsedMrp = mrpText.filter { it.isDigit() }.toLongOrNull() ?: parsedPrice
                            val parsedStock = stockText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                            val parsedRating = ratingText.toDoubleOrNull()?.coerceIn(0.0, 5.0) ?: 4.5
                            val finalImage = if (customUrlInput.trim().startsWith("http")) {
                                customUrlInput.trim()
                            } else {
                                imageUrl
                            }
                            val parsedSizes = sizesText.split(",")
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .take(10)
                                .ifEmpty { listOf("Free Size") }

                            when {
                                title.trim().length < 2 -> errorMsg = "Enter a product title (at least 2 characters)."
                                parsedPrice < 1L -> errorMsg = "Enter a valid selling price (₹1 or more)."
                                else -> {
                                    errorMsg = null
                                    onSave(
                                        editingProduct?.id,
                                        title.trim(),
                                        description.trim(),
                                        category,
                                        parsedPrice,
                                        maxOf(parsedPrice, parsedMrp),
                                        finalImage,
                                        parsedSizes,
                                        parsedStock,
                                        parsedRating,
                                        active,
                                        freeDelivery,
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_product_btn"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = if (editingProduct == null) "Publish Product to KB Mart" else "Save Changes",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (errorMsg != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Image Picker Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Product Photo", style = MaterialTheme.typography.titleMedium)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isProcessingPhoto) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                ProductImage(
                                    imageUrl = if (customUrlInput.trim().startsWith("http")) customUrlInput.trim() else imageUrl,
                                    contentDescription = title,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_photo_btn"),
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick from Gallery")
                            }
                            Text(
                                text = "Compressed automatically so all APK users see it.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text("Or choose a studio photo:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PresetImages.ALL.forEach { (presetKey, label) ->
                            val selected = imageUrl == presetKey && customUrlInput.isBlank()
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        imageUrl = presetKey
                                        customUrlInput = ""
                                    }
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .padding(6.dp),
                            ) {
                                ProductImage(
                                    imageUrl = presetKey,
                                    contentDescription = label,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customUrlInput,
                        onValueChange = { customUrlInput = it },
                        label = { Text("Or Paste Image URL (https://…)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Product Details Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Basic Details", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Product Title *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_title_input"),
                    )

                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StoreCategories.ALL.forEach { cat ->
                            FilterChip(
                                selected = cat == category,
                                onClick = {
                                    category = cat
                                    if (editingProduct == null) {
                                        sizesText = StoreCategories.DEFAULT_SIZES[cat]?.joinToString(", ") ?: "Free Size"
                                    }
                                },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it.filter { ch -> ch.isDigit() }.take(7) },
                            label = { Text("Selling Price (₹) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("product_price_input"),
                        )
                        OutlinedTextField(
                            value = mrpText,
                            onValueChange = { mrpText = it.filter { ch -> ch.isDigit() }.take(7) },
                            label = { Text("MRP (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("product_mrp_input"),
                        )
                    }

                    if (discountPreview > 0) {
                        Text(
                            text = "Shoppers see $discountPreview% OFF badge!",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }

                    OutlinedTextField(
                        value = sizesText,
                        onValueChange = { sizesText = it },
                        label = { Text("Sizes (comma separated)") },
                        placeholder = { Text("S, M, L, XL") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = stockText,
                            onValueChange = { stockText = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("Stock Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = ratingText,
                            onValueChange = { ratingText = it.take(3) },
                            label = { Text("Rating (0-5)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description / Fabric / Notes") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Free Delivery", style = MaterialTheme.typography.titleSmall)
                            Text("Show Free Delivery badge on card", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = freeDelivery, onCheckedChange = { freeDelivery = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Visible to Customers", style = MaterialTheme.typography.titleSmall)
                            Text("Turn off to temporarily hide item", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        }
    }
}
