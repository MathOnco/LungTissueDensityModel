package _Raf._Thesis.VisAndDataMods

import HAL.Tools.FileIO
import HAL.Util
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.get
import _Raf._Thesis.indices

class TumorDataRecorder(G:NSCLC,val recordFreq:Int=0,val outputName:String?=null,val InTumor:(i:Int)->Boolean):NSCLCMod(G){
    val labels=arrayOf("Tick","Population","AvgDist","SurfaceArea","Volume")
    val outData=ArrayList<DoubleArray>()
    val mask=BooleanArray(G.length)
    val scratch1=BooleanArray(G.length)
    val scratch2=ArrayList<Int>()
    val hood=Util.VonNeumannHood3D(false)
    override fun StepPost() {
        if(recordFreq>0&&G.tick%recordFreq==0) {
            RecordStep()
        }
    }

    fun RecordStep(){
        val dataRow=DoubleArray(5)
        dataRow[0]=G.tick.toDouble()
        dataRow[1]=G.TotalPop("tumor").toDouble()
        var distSum=0.0
        G.ForIinType("tumor"){p,i->
            distSum+=p[i]*Util.Dist(G.ItoX(i).toDouble(),G.ItoY(i).toDouble(),G.ItoZ(i).toDouble(),(G.xDim/2).toDouble(),(G.yDim/2).toDouble(),(G.zDim/2).toDouble())
        }
        dataRow[2]=distSum/dataRow[1]
        G.BorderFindMask(mask,hood,scratch1,scratch2,0){i,x,y,z->InTumor(i)}
        dataRow[3]=mask.fold(0){acc,b->if(b)acc+1 else acc}.toDouble()
        var volSum=0;for(i in G.indices){if(InTumor(i))volSum++}
        dataRow[4]=volSum.toDouble()
        outData.add(dataRow)
    }

    fun GetData()=Array<DoubleArray>(outData.size){outData[it]}

    fun GetLabels()=labels

    override fun End(){
        outputName?.let {
            val outFile=FileIO("$it.csv","w")
            outFile.Write(Util.ArrToString(labels,",")+"\n")
            for(line in outData) {
                outFile.Write(Util.ArrToString(line,",")+"\n")
            }
            outFile.Close()
        }
    }
}