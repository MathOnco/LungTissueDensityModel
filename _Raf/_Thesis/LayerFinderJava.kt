package _Raf._Thesis

import HAL.GridsAndAgents.Grid3Dint

open class LayerFinderJava(xDim:Int,yDim:Int,zDim:Int,val InLayers:(Int)->Boolean):Grid3Dint(xDim,yDim,zDim) {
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
        for(i in prevLayer) {
            if(IsOuterLayer(i)) {
                nextLayer.add(i)
                this[i]=1
            }
        }
        var temp=prevLayer
        prevLayer=nextLayer
        nextLayer=temp
        iLayer=2
        do {
            nextLayer.clear()
            for(i in prevLayer) {
                FindInnerNeighbors(i)
            }
            var temp=prevLayer
            prevLayer=nextLayer
            nextLayer=temp
            iLayer++
        } while(prevLayer.size>0)
        maxLayer=if(nextLayer.size==0) iLayer-2 else iLayer-1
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

    private fun AddInnerNeighbor(i:Int) {
        if(this[i]==INNER_LAYER) {
            this[i]=iLayer
            nextLayer.add(i)
        }
    }

    private fun FindInnerNeighbors(i:Int) {
        val x=ItoX(i)
        val y=ItoY(i)
        val z=ItoZ(i)
        if(this.In(x+1,y,z)) AddInnerNeighbor(I(x+1,y,z))
        if(this.In(x-1,y,z)) AddInnerNeighbor(I(x-1,y,z))
        if(this.In(x,y+1,z)) AddInnerNeighbor(I(x,y+1,z))
        if(this.In(x,y-1,z)) AddInnerNeighbor(I(x,y-1,z))
        if(this.In(x,y,z+1)) AddInnerNeighbor(I(x,y,z+1))
        if(this.In(x,y,z-1)) AddInnerNeighbor(I(x,y,z-1))
    }

    fun GetLayerAvgStats(statFun:(Int)->Double):DoubleArray {
        val avgs=DoubleArray(maxLayer)
        val cts=IntArray(maxLayer)
        for(i in indices) {
            avgs[Get(i)]+=statFun(i)
            cts[Get(i)]++
        }
        for(i in avgs.indices) {
            avgs[i]=avgs[i]/cts[i]
        }
        return avgs
    }

    fun GetLayerCounts():IntArray {
        val cts=IntArray(maxLayer)
        for(i in indices) {
            cts[Get(i)]++
        }
        return cts
    }
}