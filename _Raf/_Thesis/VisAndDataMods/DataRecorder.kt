package _Raf._Thesis.VisAndDataMods

import HAL.Tools.FileIO
import HAL.Util
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod

class DataRecorder(G:NSCLC,val recordFreq:Int=0,val outputName:String?=null):NSCLCMod(G){
    val outData=ArrayList<DoubleArray>()
    val recordings=ArrayList<()->Double>()
    val headers=ArrayList<String>()
    init{
        AddRecording("tick"){G.tick.toDouble()}
    }
    override fun StepPost() {
        if(recordFreq>0&&G.tick%recordFreq==0) {
            RecordStep()
        }
    }

    fun AddRecording(header:String,GetData:()->Double){
        recordings.add(GetData)
        headers.add(header)
    }

    fun RecordStep(){
        outData.add(DoubleArray(recordings.size){recordings[it]()})
    }

    fun GetData()=Array(outData.size){outData[it]}

    fun GetLastRow()=outData.last()

    fun GetHeaders()=headers


    override fun End(){
        outputName?.let {
            val outFile=FileIO("$it.csv","w")
            outFile.Write(Util.ArrToString(headers.toArray(),",")+"\n")
            for(line in outData) {
                outFile.Write(Util.ArrToString(line,",")+"\n")
            }
            outFile.Close()
        }
    }
}