package com.flux.docs

internal fun validQuad(p:List<Float>):Boolean {
    if(p.size!=8||p.any{!it.isFinite()||it !in 0f..1f})return false
    for(i in 0..3){
        val a=i*2;val b=((i+1)%4)*2;val c=((i+2)%4)*2
        val cross=(p[b]-p[a])*(p[c+1]-p[b+1])-(p[b+1]-p[a+1])*(p[c]-p[b])
        if(cross<=0.0001f)return false
    }
    return true
}
