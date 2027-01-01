package com.flux.docs

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.*

@Composable internal fun PdfHomeCarousel(store:DocumentStore,docs:List<Doc>,onOpen:(Doc)->Unit){
    if(docs.isEmpty())return
    val c=MaterialTheme.colorScheme
    val scope=rememberCoroutineScope()
    val haptic=LocalHapticFeedback.current
    val ids=docs.map{it.id}
    var selectedId by rememberSaveable{mutableStateOf(ids.first())}
    val safeIndex=ids.indexOf(selectedId).coerceAtLeast(0)
    val last=docs.lastIndex
    var position by remember(ids){mutableFloatStateOf(safeIndex.toFloat())}
    var motion by remember(ids){mutableStateOf<Job?>(null)}
    DisposableEffect(ids){onDispose{motion?.cancel()}}
    fun settle(target:Int,speed:Float=0f){
        val destination=target.coerceIn(0,last)
        motion?.cancel()
        selectedId=ids[destination]
        val direction=destination-position
        // A critically damped spring has no overshoot or trailing-edge jump.
        // If velocity already points away from the target, settle without it.
        val initialVelocity=if(direction*speed>0f)speed.coerceIn(-3f,3f)else 0f
        motion=scope.launch{
            animate(position,destination.toFloat(),initialVelocity,
                animationSpec=spring(Spring.DampingRatioNoBouncy,430f,visibilityThreshold=.002f)){value,_->
                position=value.coerceIn(0f,last.toFloat())
            }
            position=destination.toFloat()
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        val fontScale=LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth().height((180f*fontScale.coerceIn(1f,1.3f)).dp)){
            val full=maxWidth
            val peek=minOf(60.dp,full/3)
            val stride=(full-peek).coerceAtLeast(1.dp)
            val px=with(LocalDensity.current){stride.toPx()}
            val drag=rememberDraggableState{dx->position=(position-dx/px).coerceIn(0f,last.toFloat())}
            Layout(
                content={
                    docs.forEachIndexed{i,doc->key(doc.id){
                        val distance=i-position
                        val proximity=(1f-abs(distance)).coerceIn(0f,1f)
                        val detail=((proximity-.2f)/.8f).coerceIn(0f,1f)
                        val selected=abs(distance)<.01f&&i==safeIndex
                        PdfHeroCard(store,doc,detail,
                            if(i==last)full else (stride-9.dp).coerceAtLeast(1.dp),
                            abs(distance)<1.8f,
                            if(selected)"Open PDF "+doc.title else "Preview PDF "+doc.title,
                            selected){
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if(selected)onOpen(doc)else settle(i)
                        }
                    }}
                },
                modifier=Modifier.fillMaxSize().clipToBounds().draggable(drag,Orientation.Horizontal,enabled=last>0,
                    reverseDirection=LocalLayoutDirection.current==LayoutDirection.Rtl,
                    onDragStarted={motion?.cancel()},
                    onDragStopped={velocity->
                        val speed=-velocity/px
                        settle(carouselTarget(position,speed,docs.size),speed)
                    })
            ){measurables,constraints->
                val width=constraints.maxWidth
                val height=constraints.maxHeight
                val slots=carouselSlots(width,position,docs.size,peek.roundToPx(),9.dp.roundToPx())
                if(slots.isEmpty()){
                    val empty=measurables.map{it.measure(Constraints.fixed(0,0))}
                    layout(width,height){empty.forEach{it.placeRelative(0,0)}}
                }else{
                val children=measurables.mapIndexed{i,measurable->
                    measurable.measure(Constraints.fixed(slots[i].width,height))
                }
                layout(width,height){
                    children.forEachIndexed{i,child->child.placeRelative(slots[i].start,0)}
                }
                }
            }
        }
        if(docs.size>1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp,Alignment.CenterHorizontally),
            verticalAlignment=Alignment.CenterVertically){
            docs.indices.forEach{i->
                val fraction=(1f-abs(i-position)).coerceIn(0f,1f)
                val width=(6f+18f*fraction).dp
                val color=lerp(c.outline,c.primary,fraction)
                Box(Modifier.width(24.dp).height(24.dp).semantics{contentDescription="PDF ${i+1} of ${docs.size}"}
                    .clickable(interactionSource=remember{MutableInteractionSource()},indication=null){
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);settle(i)
                    },contentAlignment=Alignment.Center){
                    Box(Modifier.width(width).height(6.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}
private val heroThumbnails=object:LruCache<String,Bitmap>(10*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
}
private val heroSlots=Semaphore(2)

@Composable private fun PdfHeroCard(store:DocumentStore,doc:Doc,detail:Float,contentWidth:Dp,
    near:Boolean,label:String,selected:Boolean,open:()->Unit){
    val c=MaterialTheme.colorScheme
    val key=doc.id+":"+doc.externalModified+":"+doc.externalSize
    val thumb by produceState<Bitmap?>(heroThumbnails.get(key),key,near){
        value=heroThumbnails.get(key)
        if(near&&value==null)value=withContext(Dispatchers.IO){
            heroSlots.withPermit{
                heroThumbnails.get(key)?:runCatching{renderPdf(store.file(doc),0,430)}.getOrNull()?.also{heroThumbnails.put(key,it)}
            }
        }
    }
    // Details are always measured at the same width. Only the outer keylines
    // move; the text and preview never reflow or swap child layouts mid-swipe.
    // No ripple or press scale on these expanding cards.
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp))
        .background(c.primaryContainer).semantics{contentDescription=label;stateDescription=if(selected)"Selected"else"Preview"}
        .clickable(interactionSource=remember{MutableInteractionSource()},indication=null,role=Role.Button,onClick=open)){
        val artWidth=(contentWidth*.33f).coerceIn(40.dp,118.dp)
        Row(Modifier.fillMaxHeight().wrapContentWidth(Alignment.Start,unbounded=true).width(contentWidth)
            .alpha(detail).padding(16.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Box(Modifier.size(34.dp).clip(CircleShape).background(c.primary),contentAlignment=Alignment.Center){
                    Icon(Icons.Filled.ArrowOutward,null,tint=c.onPrimary,modifier=Modifier.size(20.dp))
                }
                Text(doc.title,fontWeight=FontWeight.ExtraBold,fontSize=21.sp,color=c.onPrimaryContainer,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(if(doc.externalPath!=null)"PDF · Device" else "PDF · Library",fontSize=13.sp,fontWeight=FontWeight.Bold,color=c.onPrimaryContainer,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Box(Modifier.width(artWidth).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                .background(c.surfaceContainerHigh),contentAlignment=Alignment.Center){
                thumb?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize().padding(4.dp),contentScale=ContentScale.Fit)}
                    ?:Icon(Icons.Filled.PictureAsPdf,null,tint=c.primary,modifier=Modifier.size(36.dp))
            }
        }
        Icon(Icons.Filled.PictureAsPdf,null,Modifier.align(Alignment.Center).size(26.dp).alpha(1f-detail),tint=c.onPrimaryContainer)
    }
}
