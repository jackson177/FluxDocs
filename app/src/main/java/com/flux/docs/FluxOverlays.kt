package com.flux.docs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Same surface hierarchy and expressive rounded inset rows as the Flux Files
// dialogs and Flux Weather menus; native popup anchoring/focus/dismissal is retained.
@Composable internal fun FluxMenu(
    expanded:Boolean,onDismissRequest:()->Unit,
    content:@Composable ColumnScope.()->Unit
){
    val c=MaterialTheme.colorScheme
    DropdownMenu(expanded,onDismissRequest,
        shape=RoundedCornerShape(24.dp),containerColor=c.surfaceContainerLow,
        tonalElevation=0.dp,shadowElevation=6.dp,
        modifier=Modifier.widthIn(min=208.dp,max=336.dp)){
        content()
    }
}

@Composable internal fun FluxMenuItem(
    text:@Composable ()->Unit,onClick:()->Unit,
    leadingIcon:(@Composable ()->Unit)?=null,trailingIcon:(@Composable ()->Unit)?=null
){
    val c=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(14.dp)
    DropdownMenuItem(
        text={ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight=FontWeight.SemiBold)){text()}},
        onClick=onClick,leadingIcon=leadingIcon,trailingIcon=trailingIcon,
        modifier=Modifier.padding(horizontal=7.dp,vertical=2.dp).clip(shape).background(c.surfaceContainerHigh),
        contentPadding=PaddingValues(horizontal=14.dp,vertical=5.dp),
        colors=MenuDefaults.itemColors(textColor=c.onSurface,leadingIconColor=c.primary,trailingIconColor=c.primary)
    )
}

@Composable internal fun FluxDialog(
    onDismissRequest:()->Unit,confirmButton:@Composable ()->Unit,
    title:@Composable ()->Unit,text:(@Composable ()->Unit)?=null,
    dismissButton:(@Composable ()->Unit)?=null
){
    val c=MaterialTheme.colorScheme
    AlertDialog(onDismissRequest=onDismissRequest,confirmButton=confirmButton,dismissButton=dismissButton,
        title={ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(
            fontSize=22.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=(-.4).sp)){title()}},
        text=text,shape=RoundedCornerShape(30.dp),containerColor=c.surfaceContainerHigh,
        titleContentColor=c.onSurface,textContentColor=c.onSurfaceVariant,tonalElevation=0.dp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FluxActionSheet(onDismissRequest:()->Unit,content:@Composable ColumnScope.()->Unit){
    val c=MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest=onDismissRequest,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=c.surfaceContainerLow,contentColor=c.onSurface,tonalElevation=0.dp,
        shape=RoundedCornerShape(topStart=30.dp,topEnd=30.dp),content=content)
}
