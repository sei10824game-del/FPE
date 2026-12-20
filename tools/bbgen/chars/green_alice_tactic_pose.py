"""Extra spider-fan timelines, sharing existing bones without altering geometry."""
def add_tactics(B, A, L8):
    for name, duration in (("limb_veil_thrust",44),("low_orbit_pincer",72)):
        a=A(B,name,duration,(),False)
        a.at(0,chest=(0,0,0),head=(0,0,0))
        if name == "limb_veil_thrust":
            L8(a,6,(55,75,30),-45,-20,legs=(0,1),lag=0)
            L8(a,12,(55,75,30),-45,-20,legs=(0,1),lag=0)
            L8(a,15,(-30,-45,20),30,10,legs=(0,1),side="r",lag=0)
            L8(a,22,(10,90,-10),60,35,legs=(0,),side="r",lag=0)
            a.at(22,chest=(-12,12,0),arm_r=(90,0,0))
            L8(a,40,(0,0,0),0,0,lag=0)
            a.at(44,chest=(0,0,0),arm_r=(0,0,0))
        else:
            for t,twist in ((12,12),(22,-12),(30,20),(34,-20),(44,12),(52,-20),(66,0)):
                a.at(t,chest=(-8,twist,0),head=(8,-twist,0))
                L8(a,t,(twist,10,-10),15,0,legs=(0,2),lag=0)
                L8(a,t,(-twist,-10,-10),-15,0,legs=(1,3),lag=0)
            a.at(72,chest=(0,0,0),head=(0,0,0))
            L8(a,72,(0,0,0),0,0,lag=0)
        a.done()
