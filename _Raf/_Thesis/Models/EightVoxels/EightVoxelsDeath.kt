package _Raf._Thesis.Models.EightVoxels

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid

class EightVoxelsDeath(G:NSCLC,val p1:PopGrid,val p2:PopGrid,val deathRate:Double,val deathDisplacement:Double):NSCLCMod(G){
    override fun StepDivDie() {
        for(i in p1) if(p1.Pop()>p2.Pop()) p1.AddDie(i,deathRate+deathDisplacement) else if(p1.Pop()<p2.Pop()) p1.AddDie(i,deathRate-deathDisplacement) else p1.AddDie(i,deathRate)
        for(i in p2) if(p1.Pop()>p2.Pop()) p2.AddDie(i,deathRate-deathDisplacement) else if(p1.Pop()<p2.Pop()) p2.AddDie(i,deathRate+deathDisplacement) else p2.AddDie(i,deathRate)
    }
}