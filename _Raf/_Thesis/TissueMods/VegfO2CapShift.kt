package _Raf._Thesis.TissueMods

import HAL.GridsAndAgents.Grid3Ddouble
import PDE
import _Raf._Thesis.*
import kotlin.math.min

class VegfO2CapShift(G: NSCLC,val endoCaps: Grid3Ddouble,var maxCap:Double,val o2:PDE,vegfProduction:P): NSCLCMod(G){
    val origCaps= Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    val iProd=G.AddParam(vegfProduction)
    override fun Init() {
        for(i in origCaps.indices) origCaps[i]=endoCaps[i]
    }
    override fun StepPost() {
        System.arraycopy(origCaps.field,0,endoCaps.field,0,origCaps.length)
        G.ForPops {
            val vegfProduction=it.Var(iProd)
            if(vegfProduction>0) {
                for(i in endoCaps.indices) {
                    //    val vegf = G.Total(producer, i) * productionMax * 2 * (0.5 - o2[i])
//            if(vegf>0) {
                    //endoCaps[i]=origCaps[i]+(maxCap-origCaps[i])*(vegf/(vegf+halfMaxVegf))
                    endoCaps[i]+=it[i]*vegfProduction
//            }
//            else endoCaps[i]=origCaps[i]
                }
            }
        }
        for(i in endoCaps.indices) {
            endoCaps[i]=min(maxCap,(endoCaps[i]))
        }
        }
    }