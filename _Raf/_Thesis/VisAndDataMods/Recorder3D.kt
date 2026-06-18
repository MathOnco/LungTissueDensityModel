package _Raf._Thesis.VisAndDataMods

import HAL.GridsAndAgents.Grid3Ddouble
import HAL.Tools.FileIO
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import _Raf._Thesis.get
import _Raf._Thesis.set

//very basic, designed to append binary to output file
class Recorder3D(G: NSCLC,val recordFreq:Int,val Recorder:(i:Int)->Double): LineRecorderMod(G){
    val data3D= ArrayList<Grid3Ddouble>()
    override fun StepPost() {
        if(G.tick%recordFreq==0) Record()
    }

    fun Record(){
        val sample=Grid3Ddouble(G.xDim,G.yDim,G.zDim)
        for (i in 0 until sample.length) sample[i]=Recorder(i)
        data3D.add(sample)
    }

    fun AppendSlices(out:FileIO){
        for(i in 0 until data.size) AppendSlice(i,out)
    }

    fun AppendSlice(i:Int,out:FileIO){
        for(j in 0 until data3D[i].length) out.WriteBinDouble(data3D[i][j])
    }
}