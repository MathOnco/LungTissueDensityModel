package _Raf._Thesis

import HAL.GridsAndAgents.PDEGrid3D
import HAL.Gui.GifMaker
import HAL.Gui.GridWindow
import HAL.Gui.UIGrid
import HAL.Util
import java.lang.IllegalStateException
import java.lang.Math.pow
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

class VisSaver3D(val nPoints:Int,val sideLen:Int,val name:String,val saveFreq:Int,val show:Boolean){
    val win:UIGrid
    val scale:Int
    val gif=if(saveFreq>0)GifMaker("$name.gif",0,true)else null
    init{
        scale=pow(2.0,nPoints.toDouble()).toInt()
        win=if(show)GridWindow(sideLen*scale*(nPoints+1),sideLen*scale,1,false,null) else UIGrid(sideLen*scale*(nPoints+1),sideLen*scale,1)
    }
    fun Draw(model:PDEmigrationTest3D,idx:Int){
        val visScale=pow(2.0,((nPoints)-(idx+1)).toDouble()).toInt()
        if(show||(saveFreq>0&&model.tick%saveFreq==0)) model.Draw(win,visScale,(idx+1)*scale*sideLen)
        if(saveFreq>0&&idx==nPoints-1&&model.tick%saveFreq==0)
            gif?.AddFrame(win)
    }
    fun Close(){
        gif?.Close()
        if(win is GridWindow)win.Close()
    }
}

class PDEmigrationTest3D(sideLen:Int,d6:Double,d12:Double,d8:Double,val prolifRate:Double):PDEGrid3D(sideLen,sideLen,sideLen) {
    var tick=-1
    val probs=DoubleArray(26) {
        when(it) {
            in 0 until 6->d6
            in 6 until 6+12->d12
            else->d8
        }
    }
    val hood=Util.MooreHood3D(false)

    init {
        Set(xDim/2,yDim/2,zDim/2,1E-6)
//        XYiter{x,y->
//            if(Dist(x.toDouble(),y.toDouble(),xDim/2.0,yDim/2.0)<radius)
//            Set(x,y,CenterGaussianXY(x,y))
//        }
        Update()
    }

    fun CenterGaussianXY(x:Int,y:Int):Double {
        return exp(-(pow(((x)-xDim/2.0)/(xDim/10.0),2.0)+pow(((y)-yDim/2.0)/(yDim/10.0),2.0)))
    }

    fun Migrate() {
        for(i in 0 until length) {
            val pop=Get(i)
            if(pop>0) {
                var moveSum=0.0
                ApplyHoodWithIndex(hood,i) {j,x,y,z->
                    val moveScalar=1.0
                    val movePop=probs[j]*Get(i)*moveScalar
                    moveSum+=probs[j]*moveScalar
                    if(movePop>0) {
                        Add(i,-movePop)
                        Add(x,y,z,movePop)
                    }
                    if(moveSum>1.0) throw IllegalStateException("moveRate Too Fast!")
                }
            }
        }
    }

    fun Proliferate() {
        for(i in 0 until length) {
            val divScalar=pow(1-Get(i),2.0)
            if(divScalar>0) {
                Add(i,prolifRate*divScalar*Get(i))
            }
        }
    }

    fun Draw(draw:UIGrid,scale:Int,disp:Int){
        for(x in 0 until xDim){
            for(y in 0 until xDim){
                for(x2 in 0 until scale){
                    for(y2 in 0 until scale){
                        draw.SetPix(x*scale+disp+x2,y*scale+y2,Util.HeatMapParula(Get(x,y,zDim/2)))
                    }
                }
            }
        }
    }

    fun OccupiedPop(thresh:Double):Double {
        var ct=0
        for(i in 0 until Length()){
            if(this.Get(i)>thresh){
                ct++
            }
        }
        return ct/(length*1.0)
    }

    fun Step(idx:Int,visSaver:VisSaver3D?) {
        Proliferate()
        Migrate()
        Update()
        visSaver?.Draw(this,idx)
        tick++
    }

    fun StepNoDraw(){
        Proliferate()
        Migrate()
        Update()
        tick++
    }

    fun StepDraw(idx:Int,visSaver:VisSaver3D?) {
        visSaver?.Draw(this,idx)
        tick++
    }


}

fun CompareModels3D(sideLen:Int,G1:PDEmigrationTest3D,G2:PDEmigrationTest3D):Double {
    val step1=G1.xDim/sideLen
    val step2=G2.xDim/sideLen
    var maxDif=0.0
    for(x in 0 until sideLen){
        for(y in 0 until sideLen){
            for(z in 0 until sideLen) {
                maxDif=max(maxDif,abs(G1.Get(x*step1,y*step1,z*step1)-G2.Get(x*step2,y*step2,z*step2)))
            }
        }
    }
    return maxDif
}


class PDERunner3D {

    class LinfOut3D(val nPoints:Int) {
        val out=DoubleArray(nPoints)
        val scales=DoubleArray(nPoints) {pow(2.0,it.toDouble())}
        fun GetData():DoubleArray {
            return out
        }

        fun GetHeaders():Array<String> {
            return Array<String>(nPoints) {
                pow(2.0,it.toDouble()).toString()
            }
        }
    }

    class CircularTestOut(val thresh:Double,val model:PDEmigrationTest3D){
        val data=ArrayList<Double>()
        val headers=ArrayList<String>()
        val centerX=model.xDim/2
        val centerY=model.yDim/2
        val centerZ=model.zDim/2
        init {
            headers.add("finalVol")
            headers.add("finalRad")
            headers.add("finalDay")
            data.add(0.0)
            data.add(0.0)
            data.add(0.0)
        }
        fun CircularTest(final:Boolean){
            var vol=0
            var finalVol=0
            var finalRad=0
            var maxRad=0.0
            model.IXYZiter {i,x,y,z->
                if(model.Get(i)>=thresh) {
                    vol++
                    var dist=model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z+0.5)
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y+0.5,z-0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z+0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x+0.5,y-0.5,z-0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z+0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y+0.5,z-0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z+0.5))
                    dist=max(dist,model.Dist(centerX.toDouble(),centerY.toDouble(),centerZ.toDouble(),x-0.5,y-0.5,z-0.5))
                    if(dist>maxRad) {
                        maxRad=dist
                    }
                }
            }
            for(i in 0 until model.length){
            }
            if(final){
                data.set(0,vol.toDouble())
                data.set(1,maxRad)
                data.set(2,model.tick.toDouble())
            }
            else {
                data.add(vol.toDouble())
                headers.add("vol~${model.tick}")
                data.add(maxRad)
                headers.add("rad~${model.tick}")
            }
        }

        fun GetData():ArrayList<Double> {
            return data
        }
        fun GetHeaders():Array<String> {
            return Util.ArrayListToArrayString(headers)
        }

        fun CircularTestDraw(vis:UIGrid) {
            val z=model.zDim/2
            for(x in 0 until model.xDim) {
                for(y in 0 until model.yDim) {
                    val conc=model.Get(x,y,z)
                    if(conc<thresh) {
                        vis.SetPix(x,y,Util.BLACK)
                    } else {
                        vis.SetPix(x,y,Util.HeatMapParula(conc))
                    }
                }
            }
        }
    }

    fun OneParamSphericalTest(sideLen:Int,moveRate:Double,moveRate12:Double,prolifRate:Double,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int):CircularTestOut {
//        val moveRate6=moveRate*(1.0+viscosity)
////        val moveRate8=moveRate*(1.0/3+viscosity*sqrt(1.0/3))
//        val moveRate12=moveRate*(1.0/2+viscosity*sqrt(1.0/2))
//        val moveRate8=0.0
        val moveRate6=moveRate
        val moveRate12=moveRate*moveRate12
        val moveRate8=0.0
        if(moveRate6<0||moveRate8<0||moveRate12<0) throw IllegalArgumentException("Move Rate < 0! move6:$moveRate6 move8:$moveRate8 move12:$moveRate12")
        return SphericalTestBase(sideLen, moveRate6, moveRate12, moveRate8, prolifRate, steps, saveFreq, recFreq, show, gifName, stopVol, initPop, visScale)
    }

    fun SphericalTest(sideLen:Int,moveRate:Double,moveRate12:Double,moveRate8:Double,prolifRate:Double,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int,scale8_12:Boolean):CircularTestOut {
        val moveRate12=moveRate12*moveRate
        val moveRate8=if(scale8_12) moveRate8*moveRate12 else moveRate8*moveRate
        return SphericalTestBase(sideLen, moveRate, moveRate12, moveRate8, prolifRate, steps, saveFreq, recFreq, show, gifName, stopVol, initPop, visScale)
    }
    fun SphericalTestBase(sideLen:Int,moveRate6:Double,moveRate12:Double,moveRate8:Double,prolifRate:Double,steps:Int,saveFreq:Int,recFreq:Int,show:Boolean,gifName:String?,stopVol:Double,initPop:Double,visScale:Int):CircularTestOut {
        val model=PDEmigrationTest3D(sideLen,moveRate6,moveRate12,moveRate8,prolifRate)
        model.Set(model.xDim/2,model.yDim/2,model.zDim/2,initPop)
        model.Update()
        val out=CircularTestOut(1E-6,model)
        var vis:UIGrid?=null
        if(show) vis=GridWindow(model.xDim,model.yDim,visScale,false,null)
        else if(saveFreq>0&&gifName!=null) {
            vis=UIGrid(model.xDim,model.yDim,visScale)
        }
        val gif=if(gifName!=null&&saveFreq>0) GifMaker("$gifName.gif",0,true) else null
        for(i in 0 until steps) {
            model.StepNoDraw()
            if((saveFreq>0&&model.tick%saveFreq==0&&gifName!=null)||show) vis?.let {out.CircularTestDraw(it)}
            if(saveFreq>0&&model.tick%saveFreq==0&&gifName!=null) gif?.let {it.AddFrame(vis)}
            if(recFreq>0&&model.tick%recFreq==0) out.CircularTest(false)
            if(stopVol>0&&model.OccupiedPop(1E-6)>=stopVol) break
        }
        vis?.let{ vis->
            out.CircularTestDraw(vis)
            gifName?.let{vis.ToPNG("$it.png")}
        }
        if(vis is GridWindow) vis.Close()
        gif?.Close()
        out.CircularTest(true)
        return out
    }
    fun LinfCompare3D(nPoints:Int,sideLen:Int,moveRate6:Double,moveRate12:Double,moveRate8:Double,prolifRate:Double,steps:Int,radius:Double,saveFreq:Int,show:Boolean,gifName:String):PDEout {
        val out=PDEout(nPoints)
        val vis=if(show||saveFreq>0)VisSaver3D(nPoints,sideLen,gifName,saveFreq,show)else null
        val models=Array<PDEmigrationTest3D>(nPoints+1){
            val scale=pow(2.0,it.toDouble()).toInt()
            PDEmigrationTest3D(sideLen*scale,moveRate6*scale*scale,moveRate12*scale*scale,moveRate8*scale*scale,prolifRate)
        }
        for(i in 0 until steps) {
            var done=true
            for(j in -1 until nPoints) {
//                    println("${models[j+1].OccupiedPop(1E-6)} ${models[j+1].length/2}")
                if(models[j+1].OccupiedPop(1E-6)>0.5) {
                    models[j+1].StepDraw(j,vis)
                } else {
                    models[j+1].Step(j,vis)
                    done=false
                }
            }
            if(done) {
                break
            }
        }
        for(j in 0 until nPoints){
            out.out[j]=CompareModels3D(sideLen,models[j],models[j+1])
        }
        vis?.Close()
        return out
    }
}

fun main() {
    val runner=PDERunner3D()
//    LinfCompare(3,30,1E-3,0.0,3000,10,true,"DiffusionModel"),","))
//    val occupiedRecord=DoubleArray(6)
//    Util.MultiThread(6){
//        val scale=it+1
//        val G=PDEmigrationTest(29*scale,1.0,2.0,1E-3*scale*scale,0.0,0.0,0.25)
//        val win=GridWindow(G.xDim,G.yDim,10/scale)
//        for(i in 0 until 1000) {
////            G.Diffusion(1E-3*scale*scale)
////            G.Proliferate()
//            G.Migrate(){1.0}
//            G.Update()
//            G.Draw(win)
//        }
//        occupiedRecord[it]=G.OccupiedPop(0.1)
//    }
//    val out=FileIO("occupiedRecord.csv","w")
//    out.Write("Scale,Occupied_Fraction\n")
//    for(i in occupiedRecord.indices){
//        out.Write("$i,${occupiedRecord[i]}\n")
//    }
//    out.Close()
//    println("done")
}