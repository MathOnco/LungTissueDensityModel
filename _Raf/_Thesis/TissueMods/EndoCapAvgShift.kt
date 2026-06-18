package _Raf._Thesis.TissueMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import PopGrid
import kotlin.math.abs

class EndoCapAvgShift(G:NSCLC,val endoCaps:Grid3Ddouble,val endo:PopGrid,val dr:Double,val gr:Double,val changeThresh:Double):NSCLCMod(G){
    val endoCapsOrig=Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    var avg=0.0
    override fun Init() {
        for(i in 0 until endoCaps.length) endoCapsOrig[i]=GetLocalSteadyStatePop(dr,gr,endoCaps[i])
        avg=endoCapsOrig.GetAvg()
    }
    override fun StepPost() {
        for(i in 0 until endoCaps.length){
//            if(endo.Get(i)==0){
//                endoCaps[i]=avg
//            }
            val cap=endoCapsOrig[i]
            val prop=endo[i]/cap
            if(prop<changeThresh) {
                val newEndoCap=(prop)*(endoCapsOrig[i]-avg)+avg
                if(abs(newEndoCap-avg)<abs(endoCaps[i]-avg))
                    endoCaps[i]=newEndoCap
            }
        }
    }
}