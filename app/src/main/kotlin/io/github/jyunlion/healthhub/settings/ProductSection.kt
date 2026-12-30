package io.github.jyunlion.healthhub.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.product.ProductSettings

@Composable
fun ProductSection(products: ProductSettings) {
    val online by products.online.collectAsStateWithLifecycle()
    SwitchRow(R.string.scan_online, online == true, products::allowOnline)
    Secondary(stringResource(R.string.scan_online_detail))
}
