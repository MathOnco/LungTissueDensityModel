package _Raf._Thesis.InitMods

import _Raf._Thesis.NSCLC
import _Raf._Thesis.NSCLCMod
import PopGrid
import _Raf._Thesis.IXYZiter

class InitCells(G:NSCLC,val cells:PopGrid,val GetPop:(i:Int,x:Int,y:Int,z:Int)->Int):NSCLCMod(G){
    override fun Init(){
        G.IXYZiter{i,x,y,z->cells.Divide(i,GetPop(i,x,y,z))}
    }
}

class OnInitMod(G:NSCLC,val InitFun:()->Unit):NSCLCMod(G){
    override fun Init(){
        InitFun()
    }
}