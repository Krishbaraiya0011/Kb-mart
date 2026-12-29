package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.OrderLineItem
import com.example.data.Product
import com.example.data.StoreRepository
import com.example.data.UiState
import com.example.data.WhatsAppHelper
import com.example.data.authStateFlow
import com.example.data.isStoreOwner
import com.example.data.signOut
import com.example.ui.StoreEvent
import com.example.ui.StoreViewModel
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AddEditProductScreen
import com.example.ui.screens.AdminStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CartCheckoutScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.ExpressCheckoutItem
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.theme.KBMartTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KBMartTheme {
                AppRoot()
            }
        }
    }
}

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    CATEGORIES(R.string.nav_categories, Icons.Filled.Category, Icons.Outlined.Category, "nav_categories"),
    ORDERS(R.string.nav_orders, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_orders"),
    SELLER(R.string.nav_seller, Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_seller"),
    ACCOUNT(R.string.nav_account, Icons.Filled.Person, Icons.Outlined.Person, "nav_account"),
}

private sealed interface SubScreen {
    data object None : SubScreen
    data class ProductDetail(val product: Product) : SubScreen
    data class Checkout(val expressItem: ExpressCheckoutItem? = null) : SubScreen
    data class AddEditProduct(val editingProduct: Product? = null) : SubScreen
}

@Composable
private fun AppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            KBMartApp(user = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KBMartApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOwner = remember(user) { user.isStoreOwner() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StoreViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StoreViewModel(
                    repository = StoreRepository(db),
                    currentUserId = user.uid,
                    currentUserEmail = user.email.orEmpty(),
                    isOwner = isOwner,
                )
            }
        },
    )

    val storeConfig by viewModel.storeConfig.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val cartCount by viewModel.cartCount.collectAsStateWithLifecycle()
    val wishlistIds by viewModel.wishlistIds.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var subScreen by remember { mutableStateOf<SubScreen>(SubScreen.None) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StoreEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                is StoreEvent.LaunchWhatsAppOrder -> {
                    val msg = WhatsAppHelper.buildOrderMessage(
                        storeName = event.storeConfig.storeName,
                        order = event.order,
                    )
                    val launched = WhatsAppHelper.openWhatsAppChat(
                        context = context,
                        phoneDigitsWithCountryCode = event.storeConfig.fullWhatsappDigits(),
                        message = msg,
                    )
                    if (launched) {
                        viewModel.markOrderWhatsappSent(event.order.id)
                    } else {
                        snackbarHostState.showSnackbar("WhatsApp not found. Tap Send on WhatsApp inside Orders.")
                    }
                }
            }
        }
    }

    val openWhatsAppSupport: () -> Unit = {
        val msg = WhatsAppHelper.buildGeneralSupportMessage(storeConfig.storeName)
        WhatsAppHelper.openWhatsAppChat(
            context = context,
            phoneDigitsWithCountryCode = storeConfig.fullWhatsappDigits(),
            message = msg,
        )
    }

    // Full-screen secondary destinations with BackHandler inside each screen
    when (val activeSub = subScreen) {
        is SubScreen.ProductDetail -> {
            val latestProduct = (productsState as? UiState.Success)?.data
                ?.firstOrNull { it.id == activeSub.product.id }
                ?: activeSub.product
            ProductDetailScreen(
                product = latestProduct,
                storeConfig = storeConfig,
                isWishlisted = latestProduct.id in wishlistIds,
                isBusy = isBusy,
                onBack = { subScreen = SubScreen.None },
                onWishlistToggle = { viewModel.toggleWishlist(latestProduct.id) },
                onAddToCart = { size, qty ->
                    viewModel.addToCart(latestProduct, size, qty)
                },
                onBuyNowWhatsApp = { size, qty ->
                    subScreen = SubScreen.Checkout(
                        expressItem = ExpressCheckoutItem(
                            lineItem = OrderLineItem(
                                productId = latestProduct.id,
                                title = latestProduct.title,
                                size = size,
                                qty = qty,
                                unitPrice = latestProduct.price,
                            ),
                            imageUrl = latestProduct.imageUrl,
                            freeDelivery = latestProduct.freeDelivery,
                        )
                    )
                },
            )
            return
        }

        is SubScreen.Checkout -> {
            CartCheckoutScreen(
                cartItems = cartItems,
                expressItem = activeSub.expressItem,
                userProfile = userProfile,
                storeConfig = storeConfig,
                isBusy = isBusy,
                computeDeliveryCharge = viewModel::computeDeliveryCharge,
                onBack = { subScreen = SubScreen.None },
                onExploreStore = {
                    subScreen = SubScreen.None
                    currentTab = MainTab.HOME
                },
                onUpdateCartQty = viewModel::updateCartQty,
                onRemoveCartItem = viewModel::removeFromCart,
                onPlaceOrder = { name, phone, addr, pin, note, payment, overrideItems, delivery, onCreated ->
                    viewModel.placeOrderAndDispatchWhatsApp(
                        customerName = name,
                        customerPhone = phone,
                        deliveryAddress = addr,
                        pincode = pin,
                        note = note,
                        paymentMethod = payment,
                        itemsOverride = overrideItems,
                        deliveryCharge = delivery,
                        onOrderCreated = onCreated,
                    )
                },
                onResendWhatsApp = { order ->
                    val msg = WhatsAppHelper.buildOrderMessage(storeConfig.storeName, order)
                    val ok = WhatsAppHelper.openWhatsAppChat(
                        context = context,
                        phoneDigitsWithCountryCode = storeConfig.fullWhatsappDigits(),
                        message = msg,
                    )
                    if (ok) viewModel.markOrderWhatsappSent(order.id)
                },
                onGoToOrders = {
                    subScreen = SubScreen.None
                    currentTab = MainTab.ORDERS
                },
            )
            return
        }

        is SubScreen.AddEditProduct -> {
            AddEditProductScreen(
                editingProduct = activeSub.editingProduct,
                isBusy = isBusy,
                onBack = { subScreen = SubScreen.None },
                onSave = { id, title, desc, cat, price, mrp, img, sizes, stock, rating, active, freeDel ->
                    viewModel.saveProduct(
                        editingProductId = id,
                        title = title,
                        description = desc,
                        category = cat,
                        price = price,
                        mrp = mrp,
                        imageUrl = img,
                        sizes = sizes,
                        stockCount = stock,
                        rating = rating,
                        active = active,
                        freeDelivery = freeDel,
                        onSuccess = { subScreen = SubScreen.None },
                    )
                },
            )
            return
        }

        SubScreen.None -> Unit
    }

    val visibleTabs = remember(isOwner) {
        if (isOwner) MainTab.entries
        else MainTab.entries.filter { it != MainTab.SELLER }
    }

    val allProductsList = (productsState as? UiState.Success)?.data ?: emptyList()
    val ordersCount = (ordersState as? UiState.Success)?.data?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_kbmart_logo_trimmed),
                                contentDescription = stringResource(R.string.cd_kb_mart_logo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = storeConfig.storeName,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (isOwner) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Text(
                                                text = "OWNER",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = storeConfig.tagline,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { subScreen = SubScreen.Checkout(expressItem = null) },
                            modifier = Modifier.testTag("topbar_cart_btn"),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (cartCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text(if (cartCount > 9) "9+" else "$cartCount")
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ShoppingCart,
                                    contentDescription = stringResource(R.string.cd_cart),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(12.dp))
                        visibleTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        MainTab.HOME -> HomeScreen(
                            storeConfig = storeConfig,
                            productsState = filteredProducts,
                            wishlistIds = wishlistIds,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            isOwner = isOwner,
                            isBusy = isBusy,
                            onSearchChange = viewModel::setSearchQuery,
                            onCategorySelected = viewModel::setSelectedCategory,
                            onProductClick = { subScreen = SubScreen.ProductDetail(it) },
                            onWishlistToggle = viewModel::toggleWishlist,
                            onOpenWhatsAppSupport = openWhatsAppSupport,
                            onAddProductClick = { subScreen = SubScreen.AddEditProduct(null) },
                            onSeedStarterClick = viewModel::seedStarterCatalog,
                        )

                        MainTab.CATEGORIES -> CategoriesScreen(
                            allProducts = allProductsList,
                            onCategorySelected = { category ->
                                viewModel.setSelectedCategory(category)
                                currentTab = MainTab.HOME
                            },
                        )

                        MainTab.ORDERS -> OrdersScreen(
                            ordersState = ordersState,
                            onSendToWhatsApp = { order ->
                                val msg = WhatsAppHelper.buildOrderMessage(storeConfig.storeName, order)
                                val ok = WhatsAppHelper.openWhatsAppChat(
                                    context = context,
                                    phoneDigitsWithCountryCode = storeConfig.fullWhatsappDigits(),
                                    message = msg,
                                )
                                if (ok) viewModel.markOrderWhatsappSent(order.id)
                            },
                            onCancelOrder = viewModel::cancelOrder,
                            onBrowseProducts = { currentTab = MainTab.HOME },
                        )

                        MainTab.SELLER -> if (isOwner) {
                            AdminStudioScreen(
                                storeConfig = storeConfig,
                                productsState = productsState,
                                ordersState = ordersState,
                                isBusy = isBusy,
                                onAddProductClick = { subScreen = SubScreen.AddEditProduct(null) },
                                onEditProductClick = { subScreen = SubScreen.AddEditProduct(it) },
                                onToggleActive = viewModel::toggleProductActive,
                                onDeleteProduct = viewModel::deleteProduct,
                                onSeedStarterCatalog = viewModel::seedStarterCatalog,
                                onUpdateOrderStatus = viewModel::updateOrderStatus,
                                onSaveStoreConfig = viewModel::saveStoreConfig,
                            )
                        } else {
                            currentTab = MainTab.HOME
                        }

                        MainTab.ACCOUNT -> AccountScreen(
                            displayName = user.displayName.orEmpty(),
                            email = user.email.orEmpty(),
                            isOwner = isOwner,
                            wishlistCount = wishlistIds.size,
                            ordersCount = ordersCount,
                            userProfile = userProfile,
                            storeConfig = storeConfig,
                            isBusy = isBusy,
                            onSaveProfile = { profile -> viewModel.saveUserProfile(profile) },
                            onOpenWhatsAppSupport = openWhatsAppSupport,
                            onOpenSellerStudio = { currentTab = MainTab.SELLER },
                            onSignOut = { signOut(credentialManager, scope) },
                        )
                    }
                }
            }
        }
    }
}
