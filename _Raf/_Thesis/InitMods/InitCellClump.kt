package _Raf._Thesis.InitMods

import HAL.Util
import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid
import _Raf._Thesis.IXYZiter

class InitCellClump(G:NSCLC,val radius:Double,val cells:PopGrid,val xPos:Int=-1,val yPos:Int=-1,val zPos:Int=-1,val GetPop:(dist:Double,ct:Int)->Int):NSCLCMod(G){
    override fun Init(){
        val x=if(xPos<0)G.xDim/2 else xPos
        val y=if(yPos<0)G.yDim/2 else yPos
        val z=if(zPos<0)G.zDim/2 else zPos
        val hood=Util.SphereHood(true,radius)
        val ct=G.MapHood(hood,x,y,z)
        for(i in 0 until ct){
            cells.Divide(hood[i],GetPop(Util.Dist(G.xDim/2.0,G.yDim/2.0,G.zDim/2.0,G.ItoX(hood[i]).toDouble(),G.ItoY(hood[i]).toDouble(),G.ItoZ(hood[i]).toDouble()),ct))
        }
    }
}
