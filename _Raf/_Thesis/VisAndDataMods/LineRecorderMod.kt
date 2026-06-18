package _Raf._Thesis.VisAndDataMods

import HAL.GridsAndAgents.Grid3Dint
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.get
import _Raf._Thesis.indices

class SimpleRecorder(){
    val recHeaders=ArrayList<String>()
    val recData=ArrayList<Double>()

    fun GetHeaders(): Array<String> {
        return Array(recHeaders.size){recHeaders[it]}
    }
    fun GetData():DoubleArray{
        return DoubleArray(recData.size){recData[it]}
    }
    fun Record(name:String,value:Double){
        recHeaders.add(name)
        recData.add(value)
    }

}

open class LineRecorderMod(G: NSCLC):NSCLCMod(G){
    private data class Recorder(val name:String,val IsRec:(Int)->Boolean,val Rec:()->Double)
    private val recs=ArrayList<Recorder>()
    val recHeaders=ArrayList<String>()
    val recData=ArrayList<Double>()
    val headers=ArrayList<String>()
    val data=ArrayList<Double>()
    fun AddRecording(name:String,IsRecording:(Int)->Boolean,Record:()->Double){
        recs.add(Recorder(name,IsRecording,Record))
    }
    override fun StepPost() {
        for (rec in recs) {
            if (rec.IsRec(G.tick)) {
                headers.add("${rec.name}~${G.tick}")
                data.add(rec.Rec())
            }
        }
    }
    //MAY WANT TO MOVE RECORD CALLS TO THE FRONT OF THE STACK WHEN WRITING OUTPUT TO ENSURE COLS LINE UP
    fun Record(name:String,value:Double){
        recHeaders.add(name)
        recData.add(value)
    }
    fun GetHeaders(): Array<String> {
        return Array(headers.size+recHeaders.size){if (it<recHeaders.size)recHeaders[it] else headers[it-recHeaders.size]}
    }
    fun GetData():DoubleArray{
        return DoubleArray(data.size+recData.size){if (it<recData.size)recData[it] else data[it-recData.size]}
    }
    fun CopyData(other:LineRecorderMod){
        for(entry in other.recHeaders) this.recHeaders.add(entry)
        for(entry in other.recData) this.recData.add(entry)
        for(entry in other.headers) this.headers.add(entry)
        for(entry in other.data) this.data.add(entry)
    }
}

open class RegionRecorderMod(G:NSCLC,val regionMap:Grid3Dint,val regionNames:Array<String>,val UpdateRegions:(()->Unit)?):LineRecorderMod(G){
    val values=DoubleArray(regionNames.size)
    val weights=DoubleArray(regionNames.size)
    val isRecordings=ArrayList<(Int)->Boolean>()
    fun AddRegionRecording(name:String,IsRecording:(Int)->Boolean,Weight:(i:Int)->Double={it->0.0},Value:(i:Int)->Double){
        isRecordings.add(IsRecording)
        for(i in regionNames.indices){
            AddRecording(name+regionNames[i],IsRecording) {
                if(i==0) {
                    PrepRecording(Value,Weight)
                }
                if(weights[i]>0) values[i]/weights[i]
                else values[i]
            }
        }
    }
    fun RegionRecord(name:String,Weight:(i:Int)->Double={i->0.0},Value:(i:Int)->Double){
        UpdateRegions?.let{it()}
        PrepRecording(Value,Weight)
        for(i in regionNames.indices) {
            val rec=if(weights[i]>0) values[i]/weights[i] else values[i]
            recHeaders.add(name+regionNames[i])
            recData.add(rec)
        }
    }
    override fun StepPost(){
        for(isRec in isRecordings){
            if(isRec(G.tick)){
                UpdateRegions?.let{it()}
                break
            }
        }
        super.StepPost()
    }
    fun PrepRecording(Value:(i: Int) -> Double,Weight:(i: Int) -> Double){
        for(i in values.indices){
            values[i]=0.0
            weights[i]=0.0
        }
        for(i in regionMap.indices){
            val region=regionMap[i]
            if(Value(i)<0){
                val x=4
            }
            if(Weight(i)<0){
                val y=4
            }
            values[region]+=Value(i)
            weights[region]+=Weight(i)
        }
    }
}