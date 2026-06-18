package _Raf._Thesis

import HAL.GridsAndAgents.PDEGrid3D
import HAL.Gui.GifMaker
import HAL.Gui.GridWindow
import HAL.Gui.UIGrid
import HAL.Util

class PseudoPDE(xDim:Int,yDim:Int,zDim:Int,val drawLayers:IntArray?=null,val visScale:Int,show:Boolean):PDEGrid3D(xDim, yDim, zDim){
    var vis:UIGrid?=null
    var doublingSize=0
    var doublings=ArrayList<Int>()
    val centerI=I(this.xDim/2,this.yDim/2,this.zDim/2)
    init{
        if(drawLayers!=null){
            vis=if(show)GridWindow(xDim,yDim*drawLayers.size,visScale)else UIGrid(xDim,yDim*drawLayers.size,visScale)
        }
    }

    fun Migrate(hood:IntArray,probs:DoubleArray){
        for(i in 0 until length) {
            val pop=Get(i)
                ApplyHoodWithIndex(hood,i) {j,x,y,z->
                    val moveScalar=1.0-Math.pow((pop+Get(x,y,z))/2,2.0)
                    val movePop=probs[j]*Get(i)*moveScalar
                    Add(i,-movePop)
                    Add(x,y,z,movePop)
//                    println(field[i])
//                    println(deltas[i])
                }
            }
        Update()
    }
    fun Proliferate(prob:Double){
        for(i in 0 until length) {
            val divScalar=1.0-Math.pow(Get(i),2.0)
            if(divScalar>0) {
                Add(i,prob*divScalar*Get(i))
            }
                else{
                    Set(i,1.0)
                }
        }
        Update()
    }

    fun DrawLayers(DrawFn:(v:Double)->Int){
        drawLayers?.let{
            for(zi in it.indices){
                val z=drawLayers[zi]
                for(x in 0 until xDim){
                    for(y in 0 until yDim){
                        vis!!.SetPix(x,y+zi*yDim,DrawFn(Get(x,y,z)))
                    }
                }
            }
        }
    }
    fun AvgRadiusPop(centerI:Int,minReq:Double):Double {
        var sum=0.0
        for(i in indices){
            val dist=Dist(i,centerI)
            val count=Get(i)
            if(count>minReq) sum+=dist*count
        }
        return sum/field.sum()
    }
    fun AvgRadius(centerI:Int,minReq:Double):Double {
        var sum=0.0
        var occ=0
        for(i in indices){
            val count=Get(i)
            if(count>minReq) {
                val dist=Dist(i,centerI)
                sum+=dist
                occ++
            }
        }
        return sum/occ
    }

    fun MaxRadius(minReq:Double):Double{
        var maxRad=0.0
        for(i in indices) {
            if(Get(i)>minReq) {
                val dist=Dist(i,centerI)
                if(dist>maxRad)
                    maxRad=dist
            }
        }
        return maxRad
    }

    fun OccAboveReq(minReq:Double):Int{
        var occ=0
        for(i in indices){
            if(Get(i)>minReq) {
                occ++
            }
        }
        return occ
    }

    fun CountAboveReq(minReq:Double):Double {
        var sum=0.0
        for(i in indices){
            val count=Get(i)
            if(count>minReq) sum+=count
        }
        return sum
    }

    fun Run(pDiv:Double,p6:Double,p12:Double,p8:Double,stopSum:Double,minReq:Double,detectionLimit:Double,gifName:String?,recordFreq:Int) {
        val hood=Util.MooreHood3D(false)
        val gif=if(vis!=null&&gifName!=null) GifMaker("$gifName.gif",0,true) else null

        //val hood=Util.VonNeumannHood3D(false)
        val probs=DoubleArray(26){
            if(it<6)p6
            else if(it<6+12) p12
            else p8
        }
        this.Set(centerI,0.001)
        this.Update()
        for(i in 0 until 1000000){
            this.Proliferate(pDiv)
            this.Migrate(hood,probs)
            this.DrawLayers(){v->if(v>minReq)Util.HeatMapParula(v) else Util.BLACK}
            if((i+1)%recordFreq==0){
                gif?.AddFrame(vis)
            }
            val detectedVol=this.OccAboveReq(detectionLimit)
            if(detectedVol>doublingSize*2){
                doublings.add(i)
                doublingSize=detectedVol
            }
            if(this.OccAboveReq(minReq)>stopSum) {
                break
            }
        }
        gif?.Close()
    }
}



fun main(){
    val model=PseudoPDE(29,29,29,intArrayOf(6,14,22),5,true)
//    val p6=1e-6
//    val p12=p6*3.6E-2
//    val p8=p6*2.15e-3
    val p6=1e-6*0.953
    val p12=1e-6*0.0117641
    val p8=0.0
    model.Run(0.1,p6,p12,p8,6000.0,1E-6,1E-1,null,-1)
//    Util.MultiThread(3){i->
//        val model=PseudoPDE(29,29,29,intArrayOf(6,14,22),5)
//        val migRate1=1E-3
//        val migRate2=1E-3
//        val migRate3=1E-3
//        if(i==0) model.Run(1.0,migRate1,migRate1/sqrt(2.0),migRate1/sqrt(3.0),4000.0,1E-2,"pseudoPDE",10)
//        if(i==1) model.Run(0.1,migRate2,migRate2/sqrt(2.0),migRate2/sqrt(3.0),4000.0,1E-2,"pseudoPDE",10)
//        if(i==2) model.Run(0.01,migRate3,migRate3/sqrt(2.0),migRate3/sqrt(3.0),4000.0,1E-2,"pseudoPDE",10)
//    }
    //println(model.Run(1.0,1E-5,0.0,0.0,4000.0,1E-6,"pseudoPDE",10))
    //println(model.Run(1.0,1E-5,0.0,0.0,4000.0,1E-6,"pseudoPDE",10))
//    val sideLen=29;
//    val rescale=1
//    val hood=Util.MooreHood3D(false)
//    //val hood=Util.VonNeumannHood3D(false)
//    val probs=DoubleArray(26){it->
//        val start=1E-5*rescale
//        if(it<6)start
//        else if(it<6+12) start*0.002
//        else start*0.0002
//    }
//    val grid=PseudoPDE(sideLen,sideLen,sideLen,intArrayOf(sideLen/4,sideLen/2,(sideLen*3)/4),5)
//    grid.Set(sideLen/2,sideLen/2,sideLen/2,1.0)
//    grid.Update()
//    for(i in 0 until 1000000){
//        grid.Proliferate(1.0*rescale)
//        grid.Migrate(hood,probs)
//        grid.vis!!.TickPause(100)
//        grid.DrawLayers(Util::HeatMapParula)
//        if(grid.field.sum()>6000) break
//    }
//    println(grid.AvgRadius(grid.I(sideLen/2,sideLen/2,sideLen/2),0.001))
}
