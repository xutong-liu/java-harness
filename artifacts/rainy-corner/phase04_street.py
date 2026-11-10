# 第四阶段：街角设施、道路标记、电线和生活细节。
cube('VendingBody',(6.45,-.45,1.72),(1.16,.90,2.35),M['red'],'StreetProps')
cube('VendingFace',(6.45,-.916,1.85),(.95,.025,1.68),M['ink'],'StreetProps',0)
cube('VendingGlow',(6.31,-.94,2.12),(.62,.018,1.10),M['blue'],'StreetProps',0)
for row in range(3):
    for col in range(3):
        x=6.09+col*.22
        z=1.76+row*.31
        cylinder(f'VendDrink_{row}_{col}',(x,-.97,z),.065,.21,[M['white'],M['yellow'],M['teal']][col],'StreetProps',12)
cube('VendingPay',(6.85,-.95,1.90),(.15,.04,.44),M['white'],'StreetProps')
cube('VendingSlot',(6.4,-.96,.95),(.65,.04,.22),M['ink'],'StreetProps')
text('VendingTitle','COLD DRINKS',(6.45,-.95,2.76),.13,M['white'],'StreetProps')
for i,x in enumerate([6.0,6.85]):
    cylinder('Trash_'+str(i),(x,1.28,1.05),.32,.96,M['metal'],'StreetProps')
    cylinder('TrashLid_'+str(i),(x,1.28,1.55),.35,.10,[M['teal'],M['blue']][i],'StreetProps')
    cube('TrashSlot_'+str(i),(x,.97,1.28),(.28,.035,.13),M['ink'],'StreetProps')
cube('UmbrellaRack',(2.48,-2.18,.84),(.66,.50,.48),M['metal'],'StreetProps')
for i in range(3):
    x=2.25+i*.22
    cylinder('UmbrellaShaft_'+str(i),(x,-2.18,1.37),.018,.82,M['metal'],'StreetProps',8)
    sphere('ClosedUmbrella_'+str(i),(x,-2.18,1.25),(.065,.065,.34),[M['teal'],M['yellow'],M['pink']][i],'StreetProps')
    pts=[(x+.065*math.cos(a),-2.18,1.81+.065*math.sin(a)) for a in [j*math.pi/12 for j in range(17)]]
    curve('UmbrellaHandle_'+str(i),pts,.015,M['ink'])
# 自行车采用低面数圆环和管线框架。
for i,x in enumerate([-3.65,-2.42]):
    pts=[(x+.39*math.cos(j*2*math.pi/32),-2.76,.96+.39*math.sin(j*2*math.pi/32)) for j in range(32)]
    curve('BikeTyre_'+str(i),pts,.046,M['ink'],cyclic=True)
    for j in range(0,32,8):
        curve(f'BikeSpoke_{i}_{j}',[(x,-2.76,.96),pts[j]],.008,M['white'])
curve('BikeFrame',[(-3.65,-2.76,.96),(-3.2,-2.76,1.56),(-2.9,-2.76,.96),(-3.65,-2.76,.96),(-2.65,-2.76,1.55),(-2.42,-2.76,.96),(-2.9,-2.76,.96),(-3.2,-2.76,1.56)],.035,M['teal'])
curve('BikeHandle',[(-2.65,-2.76,1.55),(-2.75,-2.76,1.89),(-2.55,-2.76,1.95)],.028,M['metal'])
cube('BikeSeat',(-3.2,-2.76,1.63),(.33,.22,.08),M['ink'],'StreetProps')
cube('BikeBasket',(-2.47,-2.76,1.57),(.30,.34,.26),M['metal'],'StreetProps')
for i,y in enumerate([-3.1,5.75]):
    cylinder('UtilityPole_'+str(i),(-5.0,y,3.90),.09,7.1,M['wood'],'StreetProps',12)
    cube('PoleCrossarm_'+str(i),(-5.0,y,7.1),(1.55,.12,.12),M['ink'],'StreetProps')
    for j,x in enumerate([-5.60,-5.0,-4.4]):
        cylinder(f'Insulator_{i}_{j}',(x,y,7.23),.075,.20,M['cream'],'StreetProps',10)
for j,x in enumerate([-5.60,-5.0,-4.4]):
    pts=[]
    for i in range(17):
        t=i/16
        pts.append((x,-3.1+8.85*t,7.32-.85*4*t*(1-t)))
    curve('PowerCable_'+str(j),pts,.016,M['ink'])
for i,(x,y) in enumerate([(6.8,-3.1),(-5.5,3.5)]):
    cylinder('LampPost_'+str(i),(x,y,2.82),.065,4.85,M['ink'],'StreetProps',12)
    curve('LampArm_'+str(i),[(x,y,5.20),(x,y-.35,5.42),(x,y-.73,5.42)],.055,M['ink'])
    cube('LampHousing_'+str(i),(x,y-.73,5.37),(.50,.62,.12),M['ink'],'StreetProps')
    cube('LampBulb_'+str(i),(x,y-.73,5.30),(.40,.49,.035),M['warm'],'StreetProps',0)
for x in [3.85,6.9]:
    cylinder('RailPost_'+str(x),(x,-3.96,.97),.045,1.0,M['white'],'StreetProps',10)
for z in [.89,1.29]:
    curve('GuardRail_'+str(z),[(3.85,-3.96,z),(6.9,-3.96,z)],.042,M['white'])
for i in range(15):
    cube('DrainGrate_'+str(i),(-3.8+i*.72,-3.61,.533),(.43,.23,.012),M['ink'],'Base',0)
for i,(x,y,sx,sy) in enumerate([(-1,-5.0,1.8,.38),(3,-6.7,1.4,.36),(-6.2,-1.2,.47,1.4),(-5.5,5.5,.55,.80),(6.3,-2.8,.70,.32),(.1,-2.9,.95,.25)]):
    sphere('Puddle_'+str(i),(x,y,.35 if y<-3.8 or x<-4.3 else .538),(sx,sy,.008),M['water'],'Base')
for x in [3.4,6.8]:
    cube('ParkingLine_'+str(x),(x,-6.9,.346),(.06,1.5,.012),M['white'],'Base',0)
cube('ParkingBack',(5.1,-7.62,.346),(3.45,.06,.012),M['white'],'Base',0)
cylinder('ParkingSignPole',(7.1,-6.7,1.65),.035,2.6,M['metal'])
cube('ParkingSign',(7.1,-6.7,2.85),(.62,.06,.70),M['teal'],'StreetProps')
text('ParkingP','P',(7.1,-6.74,2.86),.49,M['white'],'StreetProps')
cube('ACBody',(5.80,3.2,3.05),(.55,1.35,.78),M['white'],'StreetProps')
pts=[(6.09,3.2+.28*math.cos(i*2*math.pi/24),3.05+.28*math.sin(i*2*math.pi/24)) for i in range(24)]
curve('ACFan',pts,.025,M['ink'],cyclic=True)
for i in range(5):
    curve('ACVent_'+str(i),[(6.09,2.95+i*.12,2.84),(6.09,2.95+i*.12,3.25)],.012,M['metal'])
cube('NoticeBoard',(6.68,4.65,2.25),(1.25,.16,1.58),M['wood'],'StreetProps')
for i in range(3):
    cube('Notice_'+str(i),(6.27+i*.40,4.55,2.30),(.32,.015,1.0),[M['cream'],M['yellow'],M['pink']][i],'StreetProps',0)
    text('NoticeText_'+str(i),['LOCAL','MUSIC','SALE'][i],(6.27+i*.40,4.53,2.43),.095,M['ink'],'StreetProps')
for i,x in enumerate([6.2,7.15]):
    cylinder('Planter_'+str(i),(x,6.3,.82),.32,.58,M['wood'])
    for j in range(3): sphere(f'Plant_{i}_{j}',(x+(j-1)*.18,6.3,1.23+(.1 if j==1 else 0)),(.23,.23,.40),M['leaf'])
cube('AlleySign',(-3.60,4.2,3.0),(.08,.70,.90),M['teal'],'StreetProps')
stage(4,['VendingBody','BikeFrame','UmbrellaRack','UtilityPole_0','GuardRail_0.89','NoticeBoard','ACBody','ParkingSign'])
