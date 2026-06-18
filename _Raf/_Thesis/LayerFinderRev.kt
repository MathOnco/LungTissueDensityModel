package _Raf._Thesis

import HAL.GridsAndAgents.Grid3Dint
import HAL.Util

/*
find everything inside
find everything touching inside, add as layer, make inside
 */

open class LayerFinderRev(xDim:Int,yDim:Int,zDim:Int,val Inside:(Int)->Boolean):Grid3Dint(xDim,yDim,zDim) {
    constructor(model:NSCLC,InLayers:(Int)->Boolean):this(model.xDim,model.yDim,model.zDim,InLayers)
    var prevLayer=ArrayList<Int>()
    var nextLayer=ArrayList<Int>()
    val hood=Util.VonNeumannHood3D(false)
    var nLayers=0
    open fun Update(){
        nLayers=0
        this.SetAll(-1)
        for(i in 0 until length) if(Inside(i)) this[i]=0
        nLayers++
        for(i in 0 until length) if(this[i]==0) SetLayer(i)
        while(nextLayer.size>0){
            val temp=prevLayer
            prevLayer=nextLayer
            nextLayer=temp
            nextLayer.clear()
            nLayers++
            for(i in prevLayer){
                SetLayer(i)
            }
        }
    }
    private fun SetLayer(i:Int){
        val ct=this.MapHood(hood,i)
        for(j in 0 until ct){
            if(this[hood[j]]==-1){
                nextLayer.add(hood[j])
                this[hood[j]]=nLayers
            }
        }
    }
    fun GetLayerAvgs(Value:(Int)->Double):DoubleArray {
        val out=DoubleArray(nLayers)
        val cts=IntArray(nLayers)
        for(i in indices){
            cts[this[i]]++
            out[this[i]]+=Value(i)
        }
        for(i in out.indices){
            out[i]=out[i]/cts[i]
        }
        return out
    }
    fun MultiLayerAvg(min:Int,max:Int,Value:(Int) -> Double):Double{
        var out=0.0
        var ct=0
        for(i in indices){
            if(this[i] in min..max){
                out+=Value(i)
                ct++
            }
        }
        return out/ct
    }
}