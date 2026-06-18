package _Raf._Thesis

import HAL.GridsAndAgents.Grid3Dint

val INNER_LAYER=Integer.MAX_VALUE

open class LayerFinder(xDim:Int,yDim:Int,zDim:Int,val InLayers:(Int)->Boolean):Grid3Dint(xDim,yDim,zDim) {
    constructor(model:NSCLC,InLayers:(Int)->Boolean):this(model.xDim,model.yDim,model.zDim,InLayers)

    var prevLayer=ArrayList<Int>()
    var nextLayer=ArrayList<Int>()
    var iLayer=0
    var maxLayer=0

    open fun Update() {
        prevLayer.clear()
        nextLayer.clear()
        iLayer=0
        for(i in indices) {
            if(!InLayers(i)) {
                this[i]=0
            } else {
                this[i]=INNER_LAYER
                prevLayer.add(i)
            }
        }
        for(i in prevLayer){
            if(IsOuterLayer(i)){
                nextLayer.add(i)
                this[i]=1
            }
        }
        var temp=prevLayer
        prevLayer=nextLayer
        nextLayer=temp
        iLayer=2
        do{
            nextLayer.clear()
            for(i in prevLayer){
                FindInnerNeighbors(i)
            }
            var temp=prevLayer
            prevLayer=nextLayer
            nextLayer=temp
            iLayer++
        }while(prevLayer.size>0)
        maxLayer=if(nextLayer.size==0)iLayer-2 else iLayer-1
    }
    private fun IsOuterLayer(i:Int):Boolean {
        val x=ItoX(i)
        val y=ItoY(i)
        val z=ItoZ(i)
        if(x+1==xDim) return true//out of bounds
        if(x-1==-1) return true
        if(y+1==yDim) return true
        if(y-1==-1) return true
        if(z+1==zDim) return true
        if(z-1==-1) return true

        if(this[I(x+1,y,z)]==0) return true
        if(this[I(x-1,y,z)]==0) return true
        if(this[I(x,y+1,z)]==0) return true
        if(this[I(x,y-1,z)]==0) return true
        if(this[I(x,y,z+1)]==0) return true
        if(this[I(x,y,z-1)]==0) return true

        return false
    }

    private fun AddInnerNeighbor(i:Int){
        if(this[i]==INNER_LAYER){
            this[i]=iLayer
            nextLayer.add(i)
        }
    }

    private fun FindInnerNeighbors(i:Int){
        val x=ItoX(i)
        val y=ItoY(i)
        val z=ItoZ(i)
        if(this.In(x+1,y,z))AddInnerNeighbor(I(x+1,y,z))
        if(this.In(x-1,y,z))AddInnerNeighbor(I(x-1,y,z))
        if(this.In(x,y+1,z))AddInnerNeighbor(I(x,y+1,z))
        if(this.In(x,y-1,z))AddInnerNeighbor(I(x,y-1,z))
        if(this.In(x,y,z+1))AddInnerNeighbor(I(x,y,z+1))
        if(this.In(x,y,z-1))AddInnerNeighbor(I(x,y,z-1))
    }

    fun GetLayerAvgStats(statFun:(Int)->Double):DoubleArray {
        val avgs=DoubleArray(maxLayer)
        val cts=IntArray(maxLayer)
        for(i in indices){
            avgs[Get(i)]+=statFun(i)
            cts[Get(i)]++
        }
        for(i in avgs.indices){
            avgs[i]=avgs[i]/cts[i]
        }
        return avgs
    }

    fun GetLayerCounts():IntArray{
        val cts=IntArray(maxLayer)
        for(i in indices){
            cts[Get(i)]++
        }
        return cts
    }
}

class TumorLayerPhenoRecorder(model:NSCLC,val phenoTypes:List<String>,InLayers:(Int) -> Boolean):LayerFinder(model,InLayers) {
    private val data=ArrayList<IntArray>()
    private val types=phenoTypes.map {model.Total(it)}
    override fun Update() {
        super.Update()
        for(i in indices) {
            if(this[i]!=0) {
                //make sure data array can take layer info
                while(data.size<=this[i]) {
                    data.add(IntArray(phenoTypes.size))
                }
                //record layer info
                val layerInfo=data[this[i]]
                for((j,t) in types.withIndex()) {
                    layerInfo[j]+=t[i]
                }
            }
        }
    }

    fun GetLayerCount(iLayer:Int,iPheno:Int):Int {
        if(data.size<=iLayer) return 0
        return data[iLayer][iPheno]
    }

    fun ClearData() {
        for(arr in data) for(i in arr.indices) arr[i]=0
    }
}

class EnviroField(model:NSCLC,val EnviroType:(i:Int)->Int):Grid3Dint(model.xDim,model.yDim,model.zDim){
    private val enviroCts=ArrayList<Int>()
    fun Update(){
        for(i in enviroCts.indices) enviroCts[i]=0
        for(i in indices){
            val type=EnviroType(i)
            this[i]=type
            while(enviroCts.size<=i){
                enviroCts.add(0)
            }
            enviroCts[i]+=1
        }
    }
    fun EnviroCt(i:Int):Int {
        return enviroCts[i]
    }
}

