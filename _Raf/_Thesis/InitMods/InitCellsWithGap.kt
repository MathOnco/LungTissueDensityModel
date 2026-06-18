package _Raf._Thesis.InitMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid

class InitCellsWithGap(G:NSCLC,val cells:PopGrid,val GapRad:Double,val GetPop:(Int)->Int):NSCLCMod(G){
    override fun Init(){
        for(i in 0 until G.length) if(G.Dist(G.xDim/2.0,G.yDim/2.0,G.zDim/2.0,G.ItoX(i)+0.5,G.ItoY(i)+0.5,G.ItoZ(i)+0.5)>GapRad) cells.Divide(i,GetPop(i))
    }
}