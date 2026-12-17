"""Test serving readiness only on the disposable schema39 lab database."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from http.cookiejar import Cookie,CookieJar
import hashlib,json,os,secrets,subprocess
from pathlib import Path
from urllib.request import build_opener,HTTPCookieProcessor
from uuid import UUID,uuid4
from api_test import Api

ROOT=Path(__file__).resolve().parents[3]
OUTPUT=ROOT/'backend/target/staff-status'
DATABASE='gcmb_staff_availability_test'
PRIVATE=OUTPUT/'ui.private.json'
PSQL=r'C:/Program Files/PostgreSQL/18/bin/psql.exe'
STORE_LAYOUT=False

def literal(value):return "'"+str(value).replace("'","''")+"'"
def sql(statement,write=False):
    if STORE_LAYOUT:
        from verify_live_api import Database as StoreDatabase
        return StoreDatabase(Path(PSQL),'gcmb_schema39_validation','gcmb_store').sql(statement,write=write)
    directory=(ROOT/'backend/target/schema39-lab/pgdata').as_posix()
    guard=f"""DO $$ BEGIN
      IF current_database()<>{literal(DATABASE)} OR inet_server_port()<>55439
         OR lower(replace(current_setting('data_directory'),chr(92),'/'))<>lower({literal(directory)})
         OR (SELECT count(*) FROM pg_tables WHERE schemaname='gcmb')<>39 THEN
        RAISE EXCEPTION 'Expected disposable staff availability lab copy'; END IF; END $$;"""
    body=guard+statement
    if write:body='BEGIN;'+body+'COMMIT;'
    process=subprocess.run([PSQL,'-X','-w','-qAt','-h','127.0.0.1','-p','55439','-U','gcmb_lab','-d',DATABASE,'-v','ON_ERROR_STOP=1'],
        input=body,text=True,encoding='utf-8',capture_output=True,env={**os.environ,'PGCLIENTENCODING':'UTF8'})
    if process.returncode:raise RuntimeError('Guarded test database statement failed; no production database was used.')
    return process.stdout.strip()

def client(token):
    api=Api(18059);jar=CookieJar()
    jar.set_cookie(Cookie(0,'GCMB_SESSION',token,None,False,'127.0.0.1',False,False,'/',True,False,None,True,None,None,{},False))
    api.client=build_opener(HTTPCookieProcessor(jar));api.client.addheaders=[('Accept','application/json')]
    return api

def main():
    global STORE_LAYOUT,OUTPUT,PRIVATE
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--keep-ui-session',action='store_true')
    parser.add_argument('--cleanup-ui',action='store_true')
    parser.add_argument('--store39',action='store_true',help='Use the guarded store39 validation copy on55459.')
    args=parser.parse_args()
    STORE_LAYOUT=args.store39
    if STORE_LAYOUT:
        OUTPUT=ROOT/'backend/target/store39-activation/staff-status'
        OUTPUT.mkdir(parents=True,exist_ok=True)
        PRIVATE=OUTPUT/'ui.private.json'
    if args.cleanup_ui:
        if PRIVATE.exists():
            saved=json.loads(PRIVATE.read_text());identifier=str(UUID(saved['sessionId']))
            sql('DELETE FROM gcmb.auth_token WHERE id='+literal(identifier)+"::uuid AND kind='SESSION';",True);PRIVATE.unlink()
        print('Temporary staff UI session removed.');return
    if PRIVATE.exists():raise RuntimeError('Remove previous UI test session first.')
    sessions=[];tokens={};session_ids={};cases=[]
    def check(name,result):
        cases.append({'name':name,'passed':bool(result)})
        if not result:raise AssertionError(name)
    passwords=sql('SELECT md5(jsonb_object_agg(id::text,password_hash)::text) FROM gcmb.user_account;')
    try:
        accounts=json.loads(sql("SELECT json_agg(row_to_json(t)) FROM (SELECT id,username,branch_id FROM gcmb.user_account WHERE username IN ('letan.hoabang','qlcs.hoabang','ketoan','letan.nguyenluongbang') AND status='ACTIVE')t;"))
        accounts={row['username']:row for row in accounts}
        branch=accounts['letan.hoabang']['branch_id']
        for name,row in accounts.items():
            token=secrets.token_urlsafe(32);identifier=str(uuid4());sessions.append(identifier);tokens[name]=token;session_ids[name]=identifier
            selected=branch if name=='qlcs.hoabang' else row['branch_id']
            sql("INSERT INTO gcmb.auth_token(id,user_id,token_hash,kind,expires_at,selected_branch_id) VALUES("+
                literal(identifier)+'::uuid,'+literal(row['id'])+'::uuid,'+literal(hashlib.sha256(token.encode()).hexdigest())+
                ",'SESSION',CURRENT_TIMESTAMP+interval '20 minutes',"+('NULL' if selected is None else literal(selected)+'::uuid')+');',True)
        reception=client(tokens['letan.hoabang']);manager=client(tokens['qlcs.hoabang'])
        employee=sql('SELECT id FROM gcmb.employee WHERE user_id='+literal(accounts['letan.hoabang']['id'])+"::uuid AND status='ACTIVE';")
        shift=sql("""INSERT INTO gcmb.scheduled_shift(branch_id,template_id,work_date,starts_at,ends_at,capacity,status,created_by)
          SELECT """+literal(branch)+"""::uuid,t.id,(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::date,
            (((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::date)::timestamp+make_interval(mins=>t.start_minute)) AT TIME ZONE 'Asia/Ho_Chi_Minh',
            (((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')::date)::timestamp+make_interval(mins=>t.end_minute)) AT TIME ZONE 'Asia/Ho_Chi_Minh',
            20,'OPEN',"""+literal(accounts['qlcs.hoabang']['id'])+"""::uuid FROM gcmb.shift_template t
          WHERE extract(hour FROM CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')*60+extract(minute FROM CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')>=t.start_minute
            AND extract(hour FROM CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')*60+extract(minute FROM CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Ho_Chi_Minh')<t.end_minute
          ON CONFLICT(branch_id,template_id,work_date) DO UPDATE SET status='OPEN',capacity=greatest(gcmb.scheduled_shift.capacity,20) RETURNING id;""",True)
        sql('INSERT INTO gcmb.shift_assignment(shift_id,employee_id,source,status,assigned_by) SELECT '+literal(shift)+'::uuid,'+literal(employee)+
            "::uuid,'MANAGER','CONFIRMED',"+literal(accounts['qlcs.hoabang']['id'])+'::uuid WHERE NOT EXISTS(SELECT 1 FROM gcmb.shift_assignment WHERE shift_id='+
            literal(shift)+'::uuid AND employee_id='+literal(employee)+"::uuid AND status='CONFIRMED');",True)
        def status():return next(row for row in reception.request('GET','/reception/orders/serving-employees') if row['id']==employee)
        initial=status()
        initial_count=initial['activeOrderCount']
        initial_rooms=set(initial['servingRoomCodes'])
        def has_workload(count, rooms=None):
            current=status()
            return (current['activeOrderCount']==count and current['serviceStatus']==('BUSY' if count else 'READY')
                and (rooms is None or current['servingRoomCodes']==sorted(rooms)))
        check('Current shift exposes the correct status and workload',has_workload(initial_count))
        client(tokens['ketoan']).request('GET','/reception/orders/serving-employees',expected=(403,))
        check('Accountant cannot read reception-only assignment endpoint',True)
        item=manager.request('POST','/branch-management/menu-items',{'name':'STAFF-READY-'+uuid4().hex[:8],
            'category':'Đồ ăn','kind':'PREPARED','salePrice':20000,'active':True,'description':'Fixture for serving availability'},files={})
        rooms=reception.request('GET','/reception/rooms');ready={row['id'] for row in manager.request('GET','/branch-management/rooms') if row['bookingStatus']=='READY'}
        chosen=[row for row in rooms if row['id'] in ready and row['operatingStatus']=='AVAILABLE' and row['capacity']>=2][:2]
        if len(chosen)!=2:
            options=reception.request('GET','/reception/booking-options')
            room_type=next(t for t in options['roomTypes'] if t['capacity']>=2)
            while len(chosen)<2:
                code='READY-'+uuid4().hex[:8].upper()
                fixture=manager.request('POST','/branch-management/rooms',{'code':code,'name':'TEST phục vụ '+code,
                    'floorNumber':1,'roomTypeId':room_type['id'],'capacity':2,'description':'Isolated availability test fixture'})
                chosen.append({'id':fixture['id']})
        bookings=[];pending=[]
        for room in chosen:
            created=reception.request('POST','/reception/bookings/walk-in',{'roomId':room['id'],'durationMinutes':60,
                'pricingMode':'HOURLY','guestCount':2,'contactName':'TEST sẵn sàng phục vụ','contactPhone':'0900000001'})
            bookings.append(created['booking']['id'])
            mr=sql('SELECT mr_code FROM gcmb.room WHERE id='+literal(room['id'])+'::uuid;')
            guest=Api(18059);session=guest.request('POST',f'/public/mr/{mr}/session',{})
            payload={'items':[{'menuItemId':item['id'],'quantity':1}],'idempotencyKey':'READY-QR-'+uuid4().hex}
            guest.request('POST',f'/public/mr/{mr}/orders',payload,headers={'X-GCMB-QR-SESSION':session['sessionToken']})
            pending.append(next(row for row in reception.request('GET','/reception/orders',query={'status':'PENDING'}) if row['bookingId']==bookings[-1]))
        command={'assignedEmployeeId':employee,'items':[{'menuItemId':item['id'],'quantity':1}]}
        other_employee=sql('SELECT id FROM gcmb.employee WHERE user_id='+literal(accounts['letan.nguyenluongbang']['id'])+'::uuid;')
        reception.request('POST',f"/reception/orders/{pending[0]['id']}/confirm",{**command,'assignedEmployeeId':other_employee},expected=(400,))
        check('Employee from another branch cannot be assigned',True)
        def confirm(order):return client(tokens['letan.hoabang']).request('POST',f"/reception/orders/{order['id']}/confirm",command)
        with ThreadPoolExecutor(max_workers=2) as pool:results=list(pool.map(confirm,pending))
        check('Both concurrent QR assignments across different rooms are accepted for the same employee',
              {row['id'] for row in results}=={row['id'] for row in pending}
              and all(row['status']=='ACCEPTED' and row['assignedEmployeeId']==employee for row in results))
        check('Both orders add their rooms to the workload',
              has_workload(initial_count+2,initial_rooms|{order['roomCode'] for order in pending}))
        again=confirm(pending[0])
        check('Repeating confirmed QR order is idempotent',again['id']==pending[0]['id'] and has_workload(initial_count+2))
        reception.request('PUT',f"/reception/orders/{pending[0]['id']}/service-status",{'status':'SERVED'})
        check('Finishing one order leaves the employee busy in the remaining room',
              has_workload(initial_count+1,initial_rooms|{pending[1]['roomCode']}))
        staff={'bookingId':bookings[0],'assignedEmployeeId':employee,'idempotencyKey':'READY-STAFF-'+uuid4().hex,
            'items':[{'menuItemId':item['id'],'quantity':1}]}
        created=reception.request('POST','/reception/orders',staff)
        check('Reception can assign a staff order to the already busy employee',
              created['status']=='ACCEPTED' and created['assignedEmployeeId']==employee and has_workload(initial_count+2))
        repeated=reception.request('POST','/reception/orders',staff)
        check('Retrying reception order does not create another assignment',
              created['id']==repeated['id'] and has_workload(initial_count+2))
        reception.request('PUT',f"/reception/orders/{pending[1]['id']}/service-status",{'status':'SERVED'})
        reception.request('PUT',f"/reception/orders/{created['id']}/service-status",{'status':'SERVED'})
        check('Finishing the remaining test orders restores the original workload and rooms',
              has_workload(initial_count,initial_rooms))
        check('Password hashes were never changed',passwords==sql('SELECT md5(jsonb_object_agg(id::text,password_hash)::text) FROM gcmb.user_account;'))
        check('Database remains39 physical tables',sql("SELECT count(*) FROM pg_tables WHERE schemaname IN ('gcmb','gcmb_store');")=='39')
        report={'database':'gcmb_schema39_validation' if STORE_LAYOUT else DATABASE,'port':55459 if STORE_LAYOUT else 55439,'backendPort':18059,'cases':cases,'passed':sum(case['passed'] for case in cases),'total':len(cases),'success':True}
        (OUTPUT/'api-verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
        if args.keep_ui_session:
            PRIVATE.write_text(json.dumps({'token':tokens['letan.hoabang'],'sessionId':session_ids['letan.hoabang'],
                'employeeId':employee,'bookingId':bookings[0],'staffOrderId':created['id']}),encoding='utf-8')
        print(f"Staff availability APIs: {report['passed']}/{report['total']} on isolated39-table lab copy.")
    finally:
        retained=session_ids.get('letan.hoabang') if args.keep_ui_session and PRIVATE.exists() else None
        removing=[identifier for identifier in sessions if identifier!=retained]
        if removing:sql('DELETE FROM gcmb.auth_token WHERE id IN('+','.join(literal(x)+'::uuid' for x in removing)+');',True)

if __name__=='__main__':main()
