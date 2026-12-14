"""Timelines shared with WildTactics.java: finite wall climb and harmless feint."""

def wall_run_pounce(Anim):
    a=Anim('wall_run_pounce',52)
    a.pose(5,body=(18,22,-18),chest=(12,12,-10),head=(-8,-18,12),arm_l=(115,15,-25),arm_r=(30,0,45),fore_r=(65,0,0),thigh_l=(68,0,-12),shin_l=(65,0,0),thigh_r=(-15,0,10))
    a.pos(5,'hips',(0,-1.2,0))
    for t,s in ((8,1),(12,-1),(17,1)):
        a.pose(t,body=(24,12,-24),chest=(15,10,-12),head=(-12,-14,18),arm_l=(110+25*s,12,-20),fore_l=(30,0,0),arm_r=(42-20*s,0,38),fore_r=(60,0,0),thigh_l=(45*s,0,-12),thigh_r=(-40*s,0,10),shin_l=(45-20*s,0,0),shin_r=(45+20*s,0,0))
    a.pose(20,body=(34,-35,20),chest=(22,-20,12),head=(-16,20,-10),arm_l=(120,-25,-30),fore_l=(12,0,0),arm_r=(100,15,25),fore_r=(12,0,0),thigh_r=(-30,0,14),thigh_l=(25,0,-12),shin_l=(55,0,0))
    a.pos(20,'hips',(0,0,0))
    a.pose(24,body=(40,-25,10),chest=(20,-15,0),head=(-24,14,-5),arm_l=(60,-35,35),fore_l=(25,0,0),arm_r=(130,25,20),fore_r=(20,0,0),thigh_r=(-35,0,10),shin_r=(55,0,0),thigh_l=(-20,0,-10),shin_l=(65,0,0))
    a.pose(36,body=(30,-10,0),chest=(15,0,0),head=(-18,6,0),arm_l=(35,0,-30),arm_r=(25,0,35),thigh_l=(60,0,-12),shin_l=(70,0,0),thigh_r=(45,0,12),shin_r=(65,0,0))
    a.pos(36,'hips',(0,-2,0));a.pos(47,'hips',(0,0,0));a.done()

def feint_reversal(anim,pose):
    anim('feint_reversal',44,[pose(0),
        pose(8,body=(12,45,-12),head=(-8,-25,4),arm_r=(140,45,55),fore_r=(35,0,0),arm_l=(50,0,-35),leg_r=(20,0,6),shin_l=(-25,0,0)),
        pose(12,body=(-28,-55,16),head=(12,25,-8),arm_r=(80,-75,-60),fore_r=(10,0,0),knife=(15,0,-20),arm_l=(25,0,-65),leg_l=(30,0,-10)),
        pose(17,body=(-15,-60,12),head=(8,30,-6),arm_r=(75,-85,-70),fore_r=(40,0,0),arm_l=(45,0,-30),leg_l=(20,0,-8)),
        pose(20,body=(8,-42,8),head=(-5,25,0),arm_r=(115,-65,-55),fore_r=(55,0,0),arm_l=(60,0,-25),leg_r=(-15,0,5)),
        pose(24,body=(-25,45,-12),head=(12,-25,4),arm_r=(90,65,65),fore_r=(8,0,0),knife=(-15,0,20),arm_l=(15,0,-50),leg_r=(30,0,8)),
        pose(30,body=(-15,55,-8),arm_r=(45,70,55),fore_r=(30,0,0),arm_l=(20,0,-35),leg_r=(20,0,5)),pose(38,body=(-5,15,-2),arm_r=(20,15,20)),pose(44)])
