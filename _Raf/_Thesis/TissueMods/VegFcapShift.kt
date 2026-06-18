package _Raf._Thesis.TissueMods

import HAL.GridsAndAgents.Grid3Ddouble
import _Raf._Thesis.*
import java.util.*

class VegfCapShift(G:NSCLC, val endoCaps:Grid3Ddouble, val halfMaxVegf:Double, val maxCap:Double, productionRate:P):NSCLCMod(G){
    val iprod=G.AddParam(productionRate)
    val origCaps=Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    val totalVegf=Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    override fun Init() {
        for(i in origCaps.indices) origCaps[i]=endoCaps[i]
//        maxCap=origCaps.GetMax()
    }
    override fun StepPost(){
        Arrays.fill(totalVegf.field,0.0)
        G.ForPops {
            val production=it.Var(iprod)
            if(production>0) for(i in it) totalVegf[i]+=production*it[i]
        }
        for(i in endoCaps.indices)
            endoCaps[i]=origCaps[i]+(maxCap-origCaps[i])*(totalVegf[i]/(totalVegf[i]+halfMaxVegf))
    }
}