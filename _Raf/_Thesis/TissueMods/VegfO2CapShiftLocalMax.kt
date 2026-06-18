package _Raf._Thesis.TissueMods

import HAL.GridsAndAgents.Grid3Ddouble
import HAL.Util
import PDE
import _Raf._Thesis.*
import java.lang.Double.max
import java.util.*


//todo: finish implementation!
class VegfO2CapShiftLocalMax(G: NSCLC, val endoCaps: Grid3Ddouble, val halfMaxVegf:Double, val maxCap:Double, val o2:PDE, val producer:String, var productionMax:Double): NSCLCMod(G){
    val origCaps= Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    val totalVegf= Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    val maxCaps= Grid3Ddouble(endoCaps.xDim,endoCaps.yDim,endoCaps.zDim)
    val capHood= Util.VonNeumannHood3D(true)
    override fun Init() {
        for(i in origCaps.indices) origCaps[i]=endoCaps[i]
//        maxCap=origCaps.GetMax()
    }
    override fun StepPost(){
        Arrays.fill(totalVegf.field,0.0)
        for(i in 0 until G.length){
            var max=0.0
            G.ApplyHood(capHood,i){x,y,z->max=max(max,endoCaps.Get(x,y,z))}
            maxCaps[i]=max
        }
        for(i in 0 until G.length){
            totalVegf[i]= if(o2[i]<0.5) 0.0 else G.Total(producer,i)*productionMax*2*(0.5-o2[i])
        }
        for(i in endoCaps.indices)
            if(maxCaps[i]>origCaps[i]) endoCaps[i]=origCaps[i]+(maxCaps[i]-origCaps[i])*(totalVegf[i]/(totalVegf[i]+halfMaxVegf))
            else endoCaps[i]=origCaps[i]
    }
}