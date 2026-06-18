package _Raf._Thesis

import HAL.GridsAndAgents.PDEGrid2D
import HAL.GridsAndAgents.PDEGrid3D
import HAL.Gui.GifMaker
import HAL.Gui.GridWindow
import HAL.Gui.UIGrid
import HAL.Tools.FileIO
import HAL.Util
import java.lang.IllegalStateException
import java.lang.Math.pow
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

class VisSaver(val nPoints:Int,val sideLen:Int,val name:String,val saveFreq:Int,val show:Boolean){
    val win:UIGrid
    val scale:Int
    val gif=if(saveFreq>0)GifMaker("$name.gif",0,true)else null
    init{
        scale=pow(2.0,nPoints.toDouble()).toInt()
        win=if(show)GridWindow(sideLen*scale*(nPoints+1),sideLen*scale,1,false,null) else UIGrid(sideLen*scale*(nPoints+1),sideLen*scale,1)
    }
    fun Draw(model:PDEmigrationTest,idx:Int){
        val visScale=pow(2.0,((nPoints)-(idx+1)).toDouble()).toInt()
        if(show||(saveFreq>0&&model.tick%saveFreq==0)) model.Draw(win,visScale,(idx+1)*scale*sideLen)
        if(saveFreq>0&&idx==2&&model.tick%saveFreq==0) gif?.AddFrame(win)
    }
    fun Close(){
        gif?.Close()
        if(win is GridWindow)win.Close()
    }
}

class PDEmigrationTest(sideLen:Int,d6:Double,d12:Double,d8:Double,val prolifRate:Double,radius:Double):PDEGrid2D(sideLen,sideLen) {
    var tick=-1
    val probs=DoubleArray(26) {
        when(it) {
            in 0 until 4->d6
            in 4 until 4+4->d12
            else->d8
        }
    }
    val hood=Util.MooreHood(false)

    init {
        Set(xDim/2,yDim/2,1E-6)
//        XYiter{x,y->
//            if(Dist(x.toDouble(),y.toDouble(),xDim/2.0,yDim/2.0)<radius)
//            Set(x,y,CenterGaussianXY(x,y))
//        }
        Update()
    }

    fun CenterGaussianXY(x:Int,y:Int):Double {
        return exp(-(pow(((x)-xDim/2.0)/(xDim/10.0),2.0)+pow(((y)-yDim/2.0)/(yDim/10.0),2.0)))
    }

    fun Migrate(migProb:(Double)->Double) {
        for(i in 0 until length) {
            val pop=Get(i)
            var moveSum=0.0
            ApplyHoodWithIndex(hood,i) {j,x,y->
                val moveScalar=1.0
                val movePop=probs[j]*Get(i)*moveScalar
                moveSum+=probs[j]*moveScalar
                if(movePop>0) {
                    Add(i,-movePop)
                    Add(x,y,movePop)
                }
                if(moveSum>1.0) throw IllegalStateException("moveRate Too Fast!")
            }
        }
        tick++
    }

    fun Proliferate() {
        for(i in 0 until length) {
            val divScalar=1-Get(i)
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
                        draw.SetPix(x*scale+disp+x2,y*scale+y2,Util.HeatMapParula(Get(x,y)))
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

    fun Step(idx:Int,visSaver:VisSaver?) {
        Proliferate()
        Migrate() {1.0}
        Update()
        visSaver?.Draw(this,idx)
        tick++
    }
    fun StepDraw(idx:Int,visSaver:VisSaver?) {
        visSaver?.Draw(this,idx)
        tick++
    }
}

fun CompareModels(sideLen:Int,G1:PDEmigrationTest,G2:PDEmigrationTest):Double {
    val step1=G1.xDim/sideLen
    val step2=G2.xDim/sideLen
    var maxDif=0.0
    for(x in 0 until sideLen){
        for(y in 0 until sideLen){
            maxDif=max(maxDif,abs(G1.Get(x*step1,y*step1)-G2.Get(x*step2,y*step2)))
        }
    }
    return maxDif
}

class PDEout(val nPoints:Int){
    val out=DoubleArray(nPoints)
    val scales=DoubleArray(nPoints){pow(2.0,it.toDouble())}
    fun GetData():DoubleArray{
        return out
    }
    fun GetHeaders():Array<String>{
        return Array<String>(nPoints){
            pow(2.0,it.toDouble()).toString()
        }
    }
}

class PDERunner {
    fun LinfCompare(nPoints:Int,sideLen:Int,moveRateVN:Double,moveRateM:Double,prolifRate:Double,steps:Int,radius:Double,saveFreq:Int,show:Boolean,gifName:String):PDEout {
        val out=PDEout(nPoints)
        val vis=if(show||saveFreq>0)VisSaver(nPoints,sideLen,gifName,saveFreq,show)else null
        val models=Array<PDEmigrationTest>(nPoints+1){
            val scale=pow(2.0,it.toDouble()).toInt()
            PDEmigrationTest(sideLen*scale,moveRateVN*scale*scale,moveRateM*scale*scale,0.0,prolifRate,radius*scale)
        }
        for(i in 0 until steps) {
            var done=true
            for(j in -1 until nPoints) {
                if(models[j+1].OccupiedPop(1E-6)>models[j+1].length/2){
                    models[j+1].StepDraw(j,vis)
                }else{
                    models[j+1].Step(j,vis)
                    done=false
                }
            }
            if(done){
                break
            }
        }
        for(j in 0 until nPoints){
            out.out[j]=CompareModels(sideLen,models[j],models[j+1])
        }
        vis?.Close()
        return out
    }
}

fun main() {
    val runner=PDERunner()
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