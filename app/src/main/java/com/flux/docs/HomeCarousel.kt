package com.flux.docs

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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

// Geometry and spring behavior ported from Flux Files HeroCarousel / CarouselMath.
internal fun docsCarouselWidth(total:Float,distance:Float,last:Boolean):Float{
    val peek=minOf(60f,total/3f)
    val active=if(last)total else total-peek
    return when{
        distance<=0->active*(1f+distance).coerceIn(0f,1f)
        distance<=1->active*(1f-distance)+peek*distance
        else->peek*(2f-distance).coerceAtLeast(0f)
    }
}

@Composable internal fun PdfHomeCarousel(store:DocumentStore,docs:List<Doc>,onOpen:(Doc)->Unit){
    if(docs.isEmpty())return
    val c=MaterialTheme.colorScheme
    val scope=rememberCoroutineScope()
    // Keep a document selected if the library refreshes; otherwise select the first.
    val ids=docs.map{it.id}
    var selectedId by rememberSaveable{mutableStateOf(ids.first())}
    val safeIndex=ids.indexOf(selectedId).coerceAtLeast(0)
    val last=docs.lastIndex
    var position by remember(ids){mutableFloatStateOf(safeIndex.toFloat())}
    var motion by remember(ids){mutableStateOf<Job?>(null)}
    DisposableEffect(ids){onDispose{motion?.cancel()}}
    fun settle(target:Int,speed:Float=0f){
        motion?.cancel()
        val destination=target.coerceIn(0,last)
        selectedId=ids[destination]
        motion=scope.launch{
            animate(position,destination.toFloat(),speed.coerceIn(-4f,4f),
                animationSpec=spring(.91f,420f)){value,_->position=value.coerceIn(0f,last.toFloat())}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        val fontScale=LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth().height((180f*fontScale.coerceIn(1f,1.3f)).dp)){
            val full=maxWidth
            val stride=(full-minOf(60.dp,full/3)).coerceAtLeast(1.dp)
            val px=with(LocalDensity.current){stride.toPx()}
            val drag=rememberDraggableState{dx->position=(position-dx/px).coerceIn(0f,last.toFloat())}
            Row(Modifier.fillMaxSize().draggable(drag,Orientation.Horizontal,enabled=last>0,
                reverseDirection=LocalLayoutDirection.current==LayoutDirection.Rtl,
                onDragStarted={motion?.cancel()},
                onDragStopped={velocity->
                    val speed=-velocity/px
                    val target=if(abs(speed)>.8f)if(speed>0)floor(position).toInt()+1 else ceil(position).toInt()-1 else (position+.5f).toInt()
                    settle(target,speed)
                })){
                docs.forEachIndexed{i,doc->
                    val distance=i-position
                    val width=docsCarouselWidth(full.value,distance,i==last).dp
                    if(width>0.dp)key(doc.id){
                        val visibility=(1f-abs(distance)*1.35f).coerceIn(0f,1f)
                        val end=if(i==last)0.dp else 9.dp*(1f-abs(distance)).coerceIn(0f,1f)
                        PdfHeroCard(store,doc,Modifier.width(width).fillMaxHeight().padding(end=end),visibility,
                            if(i==safeIndex){"Open PDF "+doc.title}else{"Preview PDF "+doc.title}){
                            if(i==safeIndex)onOpen(doc)else settle(i)
                        }
                    }
                }
            }
        }
        if(docs.size>1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally),
            verticalAlignment=Alignment.CenterVertically){
            docs.indices.forEach{i->
                val active=i==safeIndex
                val width by animateDpAsState(if(active)24.dp else 6.dp,spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMedium),label="Carousel dot")
                val color by animateColorAsState(if(active)c.primary else c.outline,tween(180),label="Carousel color")
                Box(Modifier.width(maxOf(width,16.dp)).height(24.dp).semantics{contentDescription="PDF ${i+1} of ${docs.size}"}
                    .clickable{settle(i)},contentAlignment=Alignment.Center){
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

@Composable private fun PdfHeroCard(store:DocumentStore,doc:Doc,modifier:Modifier,visibility:Float,label:String,open:()->Unit){
    val c=MaterialTheme.colorScheme
    val key=doc.id+":"+doc.externalModified+":"+doc.externalSize
    val thumb by produceState<Bitmap?>(heroThumbnails.get(key),key){
        value=heroThumbnails.get(key)
        if(value==null)value=withContext(Dispatchers.IO){
            heroSlots.withPermit{
                heroThumbnails.get(key)?:runCatching{renderPdf(store.file(doc),0,430)}.getOrNull()?.also{heroThumbnails.put(key,it)}
            }
        }
    }
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).97f else 1f,spring(Spring.DampingRatioNoBouncy),label="Card press")
    BoxWithConstraints(modifier.graphicsLayer{scaleX=scale;scaleY=scale}.clip(RoundedCornerShape(30.dp))
        .background(c.primaryContainer).semantics{contentDescription=label}
        .clickable(interactionSource=interaction,indication=LocalIndication.current,role=Role.Button,onClick=open)){
        if(maxWidth>=136.dp&&visibility>.15f){
            val artWidth=(maxWidth*.33f).coerceIn(40.dp,118.dp)
            Row(Modifier.fillMaxSize().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f).alpha(visibility),verticalArrangement=Arrangement.spacedBy(8.dp)){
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
        }else{
            Icon(Icons.Filled.PictureAsPdf,null,Modifier.align(Alignment.Center).size(26.dp),tint=c.onPrimaryContainer)
        }
    }
}
