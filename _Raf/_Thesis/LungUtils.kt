package _Raf._Thesis

import HAL.GridsAndAgents.Grid3Ddouble
import HAL.GridsAndAgents.Grid3Dint
import HAL.Gui.GridWindow
import HAL.Gui.UIGrid
import HAL.Interfaces.Grid3D
import HAL.Rand
import HAL.Tools.FileIO
import HAL.Util
import kotlin.math.max
import kotlin.math.min

data class DcmTif(val dcm:Grid3Ddouble ,val tif:Grid3Ddouble)
data class LungTumor(val lung:Grid3Ddouble,val tumor:Grid3Ddouble)
fun LoadLungDcmTif(path:String):DcmTif{
    val reader=FileIO(path,"r")
    val raw=reader.ReadLineDoubles(",")
    reader.Close()
    val zDim=raw[0].toInt(); val yDim=raw[1].toInt(); val xDim=raw[2].toInt()
    val dcm=Grid3Ddouble(xDim, yDim, zDim)
    val tif=Grid3Ddouble(xDim, yDim, zDim)
    var i=3
    val length=xDim*yDim*zDim
    var min=Double.MAX_VALUE
    var max=Double.MIN_VALUE
    for(i in 3 until length+3){
        if(raw[i]>max) max=raw[i]
        if(raw[i]<min) min=raw[i]
    }
    for(z in 0 until zDim){
        for(y in 0 until yDim){
            for(x in 0 until xDim){
//                dcm.Set(x,y,z,Util.RescaleBounded(raw[i],min,max,0.0,1.0))
                dcm.Set(x,y,z,Util.RescaleBounded(raw[i],-1000.0,100.0,0.0,1.0))
                tif.Set(x,y,z,raw[i+length])
                i++
            }
        }
    }
    return DcmTif(dcm,tif)
}

fun GetMedianDensityNotTumor(data:DcmTif):Double {
    val densities=ArrayList<Double>()
    for(i in 0 until data.tif.length) {
        if(data.tif[i]<=0) {
            densities.add(data.dcm[i])
        }
    }
    Util.Sort({i1,i2->densities[i1]<densities[i2]},{i1,i2->val temp=densities[i1];
        densities[i1]=densities[i2];
        densities[i2]=temp},densities.size)
    return densities[densities.size/2]
}
fun GetMedianDensityAroundTumor(data:DcmTif):Double {
    val hood=Util.VonNeumannHood3D(false)
    val densities=ArrayList<Double>()
    for(i in 0 until data.tif.length){
        if(data.tif[i]<=0){
            val ct=data.tif.MapHood(hood,i) {i,x,y,z-> data.tif[i]>0.0}
            if(ct>0) densities.add(data.dcm[i])
        }
    }
    Util.Sort({i1,i2->densities[i1]<densities[i2]},{i1,i2->val temp=densities[i1];
        densities[i1]=densities[i2];
        densities[i2]=temp},densities.size)
    return densities[densities.size/2]
}
fun GetMeanDensityInsideTumor(data:DcmTif):Double{
    var avg=0.0
    var ct=0
    for(i in 0 until data.tif.length){
        if(data.tif[i]>0){
            avg+=data.dcm[i]
            ct++
        }
    }
    return avg/ct
}

//NEED TO CONVERT dcm to densities
fun SeparateTumorLungProp(data:DcmTif,tumorProp:Double):LungTumor {
    val lung=Grid3Ddouble(data.dcm.xDim,data.dcm.yDim,data.dcm.zDim)
    val tumor=Grid3Ddouble(data.dcm.xDim,data.dcm.yDim,data.dcm.zDim)
    for(i in 0 until data.dcm.length) {
        if(data.tif[i]>0) {
            lung[i]=data.dcm[i]*(1-tumorProp)
            tumor[i]=data.dcm[i]*(tumorProp)
        }
        else{
            lung[i]=data.dcm[i]
        }
    }
    return LungTumor(lung,tumor)
}

fun SeparateTumorLungCutoff(data:DcmTif,cutoff:Double):LungTumor{
    val lung=Grid3Ddouble(data.dcm.xDim,data.dcm.yDim,data.dcm.zDim)
    val tumor=Grid3Ddouble(data.dcm.xDim,data.dcm.yDim,data.dcm.zDim)
    var max=0.0
    for(i in 0 until data.dcm.length){
        if(data.tif[i]>0){
            max=Math.max(data.dcm[i],max);
        }
    }
    val ratio=cutoff/max
    for(i in 0 until data.dcm.length) {
        if(data.tif[i]>0) {
            lung[i]=data.dcm[i]*(1.0-ratio)
            tumor[i]=data.dcm[i]*ratio
        }
//        if(data.tif[i]>0) {
//            lung[i]=min(data.dcm[i],cutoff)
//            tumor[i]=max(data.dcm[i]-cutoff,0.0)
//        }
        else{
            lung[i]=data.dcm[i]
        }
    }
    return LungTumor(lung,tumor)
}
//fun SeparateTumorLungCutoff(data:DcmTif,cutoff:Double):{
//    val lung=Grid3Ddouble(data.dcm.xDim,data.dcm.yDim,data.dcm.zDim)
//    for(i in 0 until data.dcm.length){
//        if(data.tif[i]>0){
//            if(data[i])
//        }
//    }
//}



fun LoadLungRaw(path:String):Grid3Dint {
        val dims:IntArray
        val raw:Grid3Dint
        val reader=FileIO(path,"r")
        val data=reader.ReadInts(",")[0]
        dims=IntArray(3){data[it]}
        raw=Grid3Dint(dims[1],dims[2],dims[0])
        var i=3
        for (z in 0 until dims[0]){
            for (x in 0 until dims[1]){
                for (y in 0 until dims[2]){
                    raw.Set(x,y,z,data[i])
                    i++
                }
            }
        }
        reader.Close()
    val min=raw.GetMin()
    val max=raw.GetMax()
//        println(raw.GetMin())
//        println(raw.GetMax())
        return raw

    }

//New loadLung function
//take median normal surrounding tissue, this is the assumed average density of normal tissue
//any density above this will be assumed tumor, with specified proportion

    fun ScaleLoadedLungZ(original:Grid3Dint,Zscale:Double,zDimOut:Int):Grid3Ddouble {
        val out=Grid3Ddouble(original.xDim,original.yDim,zDimOut)
        if(Zscale!=1.0) {
            out.XYZiter {x,y,z->
                val scaledZ=(z/Zscale)
                val below=original.Get(x,y,scaledZ.toInt())
                val above=original.Get(x,y,scaledZ.toInt()+1)
                val dist=scaledZ-scaledZ.toInt()
                out.Set(x,y,z,below*(1-dist)+above*dist)
            }
        }
        return out
    }
fun AvgScaledLung(scaled:Grid3Ddouble,scaleFactor:Int):Grid3Ddouble{
    val out=Grid3Ddouble(scaled.xDim/scaleFactor,scaled.yDim/scaleFactor,scaled.zDim/scaleFactor)
    out.XYZiter{x,y,z->
        for(ix in 0 until scaleFactor) for(iy in 0 until scaleFactor) for(iz in 0 until scaleFactor) out.Add(x,y,z,scaled.Get(x*scaleFactor+ix,y*scaleFactor+iy,z*scaleFactor+iz))
    }
    out.ScaleAll(1.0/out.GetMax())
    return out
}

fun LoadLung(path:String,zScale:Double,newZ:Int):Grid3Ddouble {
    val lung:Grid3Ddouble
    val raw:Grid3Dint=LoadLungRaw(path)
    lung=ScaleLoadedLungZ(raw,zScale,newZ)
    val maxVal=lung.GetMax()
    for(i in lung.indices) {
        lung.Set(i,lung.Get(i)/maxVal)
    }
    //println("${lung.xDim} ${lung.yDim} ${lung.zDim}")
    return lung
}

fun LoadLung2(path:String,xDim:Int,yDim:Int,zDim:Int,x:Int=-1,y:Int=-1,z:Int=-1,rng:Rand?=null):Grid3Ddouble{
    val raw=LoadLungRaw(path)
//    println("${raw.xDim},${raw.yDim},${raw.zDim}")
//    val maxVal=raw.GetMax()
//    val minVal=raw.GetMin()
    val ret=Grid3Ddouble(xDim, yDim, zDim)
    val xCorner=if(x<0)rng!!.Int(raw.xDim-xDim)else x
    val yCorner=if(y<0)rng!!.Int(raw.yDim-yDim)else y
    val zCorner=if(z<0)rng!!.Int(raw.zDim-zDim)else z
//    println("$xCorner,$yCorner,$zCorner")
    ret.XYZiter{x,y,z-> ret.Set(x,y,z,raw.Get(x+xCorner,y+yCorner,z+zCorner).toDouble()) }
//    ret.XYZiter{x,y,z-> ret.Set(x,y,z,raw.Get(x,y,z).toDouble()) }
    for(i in ret.indices) {
//        ret.Set(i,(ret.Get(i)-minVal)/(maxVal-minVal))
        ret.Set(i,Util.RescaleBounded(ret.Get(i),-1000.0,100.0,0.0,1.0))
    }
//    val win=GridWindow(30,30,10)
//    while(true) {
//        val min=raw.GetMin()
//        val max=raw.GetMax()
//        for(x in 0 until win.xDim) {
//            for(y in 0 until win.yDim) {
//                win.SetPix(x,y,Util.HeatMapRGB(raw.Get(x,y,15).toDouble(),min.toDouble(),max.toDouble()))
//            }
//        }
//    }
    return ret
}

fun LoadPartLung(path:String,zScale:Double,xDim:Int,yDim:Int,zDim:Int,rng:Rand?,x:Int=-1,y:Int=-1,z:Int=-1):Grid3Ddouble{
    val raw=LoadLungRaw(path)
    val zMax=((raw.zDim-1)*zScale).toInt()
    val scaled=ScaleLoadedLungZ(raw,zScale,zMax)
    val maxVal=scaled.GetMax()
    val minVal=scaled.GetMin()
    val ret=Grid3Ddouble(xDim, yDim, zDim)
    val xCorner=if(x<0)rng!!.Int(scaled.xDim-xDim)else x
    val yCorner=if(y<0)rng!!.Int(scaled.yDim-yDim)else y
    val zCorner=if(z<0)rng!!.Int(scaled.zDim-zDim)else z
    println("$xCorner,$yCorner,$zCorner")
    ret.XYZiter{x,y,z-> ret.Set(x,y,z,scaled.Get(x+xCorner,y+yCorner,z+zCorner)) }
    for(i in ret.indices) {
        ret.Set(i,(ret.Get(i)-minVal)/(maxVal-minVal))
    }
    return ret
}

fun LoadPartLungScaled(path:String,zScale:Double,xDim:Int,yDim:Int,zDim:Int,scaleFactor:Int,rng:Rand?,x:Int=-1,y:Int=-1,z:Int=-1):Grid3Ddouble{
    val lung=LoadPartLung(path,zScale,xDim*scaleFactor,yDim*scaleFactor,zDim*scaleFactor,rng,x,y,z)
    return AvgScaledLung(lung,scaleFactor)
}

fun LungToPNG(lung:Grid3Ddouble,path:String,scaleFactor:Int,slice:Int) {
    val writer=UIGrid(lung.xDim,lung.yDim,scaleFactor)
    for(x in 0 until lung.xDim){
        for(y in 0 until lung.yDim){
            writer.SetPix(x,y,Util.GreyScale(lung.Get(x,y,slice)))
        }
    }
    writer.ToPNG(path)
}

fun DispLung(lung:Grid3Ddouble,scaleFactor:Int,tickPause:Int){
    val win=GridWindow(lung.xDim,lung.yDim,scaleFactor,false,null)
    var z=0
    while(true){
        if(win.IsClosed()) break
        win.XYiter{x,y->win.SetPix(x,y,Util.GreyScale(lung.Get(x,y,z)))}
        z++
        if(z==lung.zDim) z=0
        win.TickPause(tickPause)
    }
}

inline fun IntGrad(input:Grid3D,gradients:Array<Grid3Ddouble>,Get:(x:Int,y:Int,z:Int)->Int){
    input.XYZiter{x,y,z->
        val center=Get(x,y,z)
        if(x<input.Xdim()-1) gradients[0].Set(x,y,z,(Get(x+1,y,z)-center).toDouble())
        if(x>0) gradients[1].Set(x,y,z,(Get(x-1,y,z)-center).toDouble())
        if(y<input.Ydim()-1) gradients[2].Set(x,y,z,(Get(x,y+1,z)-center).toDouble())
        if(y>0) gradients[3].Set(x,y,z,(Get(x,y-1,z)-center).toDouble())
        if(z<input.Zdim()-1) gradients[4].Set(x,y,z,(Get(x,y,z+1)-center).toDouble())
        if(z>0) gradients[5].Set(x,y,z,(Get(x,y,z-1)-center).toDouble())
    }
}
fun DoubleGrad(input:Grid3D,gradients:Array<Grid3Ddouble>,Get:(x:Int,y:Int,z:Int)->Double){
    input.XYZiter{x,y,z->
        val center=Get(x,y,z)
        if(x<input.Xdim()-1) gradients[0].Set(x,y,z,Get(x+1,y,z)-center)
        if(x>0) gradients[1].Set(x,y,z,Get(x-1,y,z)-center)
        if(y<input.Ydim()-1) gradients[2].Set(x,y,z,Get(x,y+1,z)-center)
        if(y>0) gradients[3].Set(x,y,z,Get(x,y-1,z)-center)
        if(z<input.Zdim()-1) gradients[4].Set(x,y,z,Get(x,y,z+1)-center)
        if(z>0) gradients[5].Set(x,y,z,Get(x,y,z-1)-center)
    }
}
fun DoubleGradPDE(input:Grid3D,gradients:Array<Grid3Ddouble>,Get:(x:Int,y:Int,z:Int)->Double){
    input.XYZiter{x,y,z->
        if(x==0) gradients[0].Set(x,y,z,(Get(x+1,y,z)-Get(x,y,z))*2)
        else if(x==input.Xdim()-1) gradients[0].Set(x,y,z,(Get(x,y,z)-Get(x-1,y,z))*2)
        else gradients[0].Set(x,y,z,Get(x+1,y,z)-Get(x-1,y,z))
        if(y==0) gradients[1].Set(x,y,z,(Get(x,y+1,z)-Get(x,y,z))*2)
        else if(y==input.Ydim()-1) gradients[1].Set(x,y,z,(Get(x,y,z)-Get(x,y-1,z))*2)
        else gradients[1].Set(x,y,z,Get(x,y+1,z)-Get(x,y-1,z))
        if(z==0) gradients[2].Set(x,y,z,(Get(x,y,z+1)-Get(x,y,z))*2)
        else if(z==input.Zdim()-1) gradients[2].Set(x,y,z,(Get(x,y,z)-Get(x,y,z-1))*2)
        else gradients[2].Set(x,y,z,Get(x,y,z+1)-Get(x,y,z-1))
    }
}
fun GetLocalSteadyStatePop(dr:Double,gr:Double,k:Double)=k-(dr*k)/gr
fun MovementSigmoid(pop:Int,cap:Int)=1-Util.Sigmoid(pop.toDouble(),cap/2.0,cap/2.0,0.0,1.0)
fun CenterDist(G:NSCLC,i:Int):Double {
    return Util.Dist(G.xDim/2.0,G.yDim/2.0,G.zDim/2.0,G.ItoX(i)+0.5,G.ItoY(i)+0.5,G.ItoZ(i)+0.5)
}

