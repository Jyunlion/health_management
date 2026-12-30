package io.github.jyunlion.healthhub.product

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.product.AmountKind
import io.github.jyunlion.healthhub.core.product.ProductAmount
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.SizeUnit
import java.math.BigDecimal
import java.math.RoundingMode

@get:StringRes
val ProductOrigin.note: Int
    get() = when (this) {
        ProductOrigin.SAVED -> R.string.product_from_saved
        ProductOrigin.ONLINE -> R.string.product_from_online
        ProductOrigin.LABEL_PHOTO -> R.string.product_from_label
        ProductOrigin.TYPED -> R.string.product_from_typed
    }

@Composable
fun ProductAmount.label(): String {
    val sized = size?.let {
        val number = BigDecimal.valueOf(it).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        stringResource(if (unit == SizeUnit.GRAM) R.string.product_grams else R.string.product_milliliters, number)
    }
    val name = when (kind) {
        AmountKind.SERVING -> stringResource(R.string.product_serving)
        AmountKind.PACKAGE -> stringResource(R.string.product_package)
        AmountKind.HUNDRED -> return sized.orEmpty()
    }
    return if (sized == null) name else stringResource(R.string.product_sized, name, sized)
}
