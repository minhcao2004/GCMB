"""Exercise meInvoice MOCK APIs on the disposable schema39 validation copy only."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime,timedelta,timezone
from decimal import Decimal,ROUND_HALF_UP
from http.cookiejar import Cookie,CookieJar
import hashlib
import json
from pathlib import Path
import secrets
import time
from urllib.request import build_opener,HTTPCookieProcessor
from uuid import uuid4,UUID
import sys
sys.dont_write_bytecode=True
from api_test import Api
from verify_live_api import Database,DATABASE,LAB,literal

ROOT=Path(__file__).resolve().parents[3]
PRIVATE=LAB/'meinvoice-ui.private.json'

def client(token):
    api=Api(18059);jar=CookieJar()
    jar.set_cookie(Cookie(0,'GCMB_SESSION',token,None,False,'127.0.0.1',False,False,'/',True,
                          False,None,True,None,None,{},False))
    api.client=build_opener(HTTPCookieProcessor(jar));api.client.addheaders=[('Accept','application/json')]
    return api

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--keep-ui-session',action='store_true')
    parser.add_argument('--cleanup-ui',action='store_true')
    parser.add_argument('--sample-email',action='store_true',help='Expect a loopback SMTP capture started for validation on port 18025.')
    args=parser.parse_args()
    db=Database(Path(r'C:/Program Files/PostgreSQL/18/bin/psql.exe'),DATABASE)
    if args.cleanup_ui:
        if PRIVATE.is_file():
            saved=json.loads(PRIVATE.read_text(encoding='utf-8'))
            identifier=str(UUID(saved['sessionId']))
            db.sql(f"DELETE FROM gcmb.auth_token WHERE id='{identifier}'::uuid AND kind='SESSION';",write=True)
            PRIVATE.unlink()
        print('Temporary UI session removed.');return
    if PRIVATE.exists(): raise RuntimeError('Clean the previous temporary UI session first.')
    before_passwords=db.password_state();sessions=[];tokens={};identifiers={};cases=[]
    def check(name,passed):
        cases.append({'name':name,'passed':bool(passed)})
        if not passed: raise AssertionError(name)
    try:
        accounts=db.accounts()
        for account in accounts:
            if account['role'] not in {'ACCOUNTANT','RECEPTIONIST','BRANCH_MANAGER'}:continue
            token=secrets.token_urlsafe(32);identifier=str(uuid4());sessions.append(identifier)
            tokens[account['role']]=token;identifiers[account['role']]=identifier
            selected='NULL' if account['branch_id'] is None else literal(account['branch_id'])+'::uuid'
            db.sql("INSERT INTO gcmb.auth_token(id,user_id,token_hash,kind,expires_at,selected_branch_id) "
                   f"VALUES('{identifier}'::uuid,{literal(account['id'])}::uuid,'{hashlib.sha256(token.encode()).hexdigest()}',"
                   f"'SESSION',CURRENT_TIMESTAMP+interval '20 minutes',{selected});",write=True)
        accountant=client(tokens['ACCOUNTANT']);reception=client(tokens['RECEPTIONIST'])
        cfg=accountant.request('GET','/accounting/tax-invoices/meinvoice/config')
        check('MOCK mode ready without credentials',cfg['ready'] and cfg['mode']=='MOCK' and 'token' not in cfg)
        check('Sample SMTP is enabled only for the requested validation run',cfg['sampleEmailReady']==args.sample_email)
        branch=next(a['branch_id'] for a in accounts if a['role']=='RECEPTIONIST')
        manager=client(tokens['BRANCH_MANAGER'])
        legacy_before=db.sql("SELECT md5(COALESCE(jsonb_agg(to_jsonb(b) ORDER BY b.id)::text,'')) FROM gcmb.bill b WHERE vat_snapshot IS NULL;")
        old_booking=db.sql("SELECT booking_id FROM gcmb.bill WHERE vat_snapshot IS NULL AND status='SETTLED' AND branch_id="+literal(branch)+"::uuid ORDER BY checkout_at DESC LIMIT 1;")
        rooms=reception.request('GET','/reception/rooms')
        states=manager.request('GET','/branch-management/rooms')
        ready={r['id'] for r in states if r['bookingStatus']=='READY'}
        room=next((r for r in rooms if r['id'] in ready and r['operatingStatus']=='AVAILABLE' and r['capacity']>=2),None)
        if room is None:
            room_type=next(t for t in reception.request('GET','/reception/booking-options')['roomTypes'] if t['capacity']>=2)
            code='VAT-'+uuid4().hex[:8].upper()
            fixture=manager.request('POST','/branch-management/rooms',{'code':code,'name':'TEST hóa đơn '+code,
                'floorNumber':1,'roomTypeId':room_type['id'],'capacity':2,'description':'Phòng thử trên database validation'})
            room={'id':fixture['id'],'roomTypeId':room_type['id']}
        created=reception.request('POST','/reception/bookings/walk-in',{
            'roomId':room['id'],'durationMinutes':60,'pricingMode':'HOURLY','guestCount':2,
            'contactName':'Mô phỏng VAT meInvoice','contactPhone':'0900000001'})
        booking=created['booking']['id']
        # Seed two served F&B fixture lines only in the guarded validation copy.
        # This test covers checkout/invoicing, not order inventory fulfilment.
        menu=json.loads(db.sql("SELECT json_agg(id) FROM (SELECT id FROM gcmb.menu_item WHERE branch_id="+literal(branch)+"::uuid AND active AND deleted_at IS NULL ORDER BY id LIMIT 2)t;"))
        if len(menu)<2:raise RuntimeError('Need two menu fixtures in validation.')
        order=str(uuid4());actor=next(a['id'] for a in accounts if a['role']=='RECEPTIONIST')
        db.sql("INSERT INTO gcmb.fb_order(id,branch_id,booking_id,allocation_id,channel,created_by,status,accepted_by,accepted_at,served_at,idempotency_key) "+
            "SELECT "+literal(order)+"::uuid,"+literal(branch)+"::uuid,"+literal(booking)+"::uuid,id,'STAFF',"+literal(actor)+"::uuid,'SERVED',"+
            literal(actor)+"::uuid,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,"+literal('VAT-TEST-'+order)+
            " FROM gcmb.room_allocation WHERE booking_id="+literal(booking)+"::uuid AND state='OCCUPIED';",write=True)
        for i,(item,price) in enumerate(zip(menu,(20000,30000))):
            db.sql("INSERT INTO gcmb.order_line(order_id,branch_id,booking_id,menu_item_id,name_snapshot,quantity,unit_price) VALUES("+
                literal(order)+"::uuid,"+literal(branch)+"::uuid,"+literal(booking)+"::uuid,"+literal(item)+"::uuid,"+
                literal('Mô phỏng phân loại '+str(i))+ ",1,"+str(price)+");",write=True)
        checkout=f'/reception/bookings/{booking}/checkout'
        base=reception.request('GET',checkout)
        # Hourly rental contributes no line until at least one whole second has elapsed.
        for _ in range(6):
            if any(row['category']=='ROOM' and row['amount']>0 for row in base['lines']): break
            time.sleep(0.5)
            base=reception.request('GET',checkout)
        check('Hourly booking has a billable room line',any(row['category']=='ROOM' and row['amount']>0 for row in base['lines']))
        check('Checkout advertises prices including VAT',base['vatRequired'] and base['vatPolicy']['priceBasis']=='INCLUSIVE')
        profiles={row['taxKey']:('FNB_EXCLUDED' if row['amount']==30000 else 'FNB_STANDARD') for row in base['lines'] if row['category']=='FNB'}
        fees=[{'reason':'Dịch vụ bổ sung mô phỏng','amount':10000,'taxProfile':'FEE_SERVICE'},
              {'reason':'Bồi thường bằng tiền mô phỏng','amount':20000,'taxProfile':'FEE_COMPENSATION'}]
        quote_body={'quotedAt':base['checkoutAt'],'quoteToken':base['quoteToken'],
            'discountPercent':12.34,'vatProfiles':profiles,'surcharges':fees}
        reception.request('POST',checkout+'/vat-quote',{**quote_body,'vatProfiles':{}},expected=(400,))
        check('F&B requires explicit classification before collection',True)
        quoted=reception.request('POST',checkout+'/vat-quote',quote_body)
        tax=quoted['vatSnapshot']
        taxable_lines=[row for row in tax['lines'] if row['invoiceEligible']]
        check('VAT is extracted from the discounted price for rooms, food and service fees',
            {row['category'] for row in taxable_lines}=={'ROOM','FNB','SURCHARGE'}
            and all(row['vatAddedAmount']==0 and row['total']==row['amount']-row['discount']
                and row['priceBasis']=='INCLUSIVE'
                and row['base']==int((Decimal(str(row['total']))*100/(100+row['rate'])).quantize(Decimal('1'),rounding=ROUND_HALF_UP)) for row in taxable_lines))
        check('No VAT is added to the customer total',quoted['vatAmount']==0
            and quoted['amount']==quoted['grossAmount']-quoted['discountAmount']
            and tax['totalVatAmount']==sum(row['vat'] for row in tax['lines'])
            and {row['rate'] for row in tax['lines']}=={0,8,10})
        issued_bill=reception.request('POST',checkout,{
            **quote_body,'inspected':True,'inspectionNote':'Validation only','overtimeConfirmed':True,
            'overtimeAmount':base['overtimeAmount'],'unservedConfirmed':True,'payableAmount':quoted['payableAmount']})
        bill=issued_bill['id']
        check('Issued bill preserves the exact VAT quote',issued_bill['vatAmount']==quoted['vatAmount'] and issued_bill['amount']==quoted['amount'] and issued_bill['remaining']==quoted['payableAmount'])
        immutable=False
        try:db.sql("UPDATE gcmb.bill SET vat_amount=vat_amount+1 WHERE id="+literal(bill)+"::uuid;",write=True)
        except RuntimeError:immutable=True
        check('Database rejects changing VAT after bill issuance',immutable)
        bill_path=f'/reception/bills/{bill}'
        reception.request('POST',bill_path+'/payment-plan',{'method':'CASH','cashTendered':issued_bill['remaining']})
        paid=reception.request('POST',bill_path+'/complete')
        again=reception.request('POST',bill_path+'/complete')
        check('Customer pays VAT inclusive amount and completion is idempotent',paid['status']=='SETTLED' and paid['remaining']==0 and paid['paid']==quoted['payableAmount'] and len(paid['payments'])==len(again['payments'])==1)
        receipt=paid['paymentReceipt']
        check('Printed payment amounts already include VAT and reconcile with the settled bill',receipt['vatAddedAmount']==0
            and sum(row['amount'] for row in receipt['lines'])==receipt['grossAmount']
            and receipt['grossAmount']-receipt['discountAmount']==paid['amount'])
        check('Legacy bills remain unchanged',legacy_before==db.sql("SELECT md5(COALESCE(jsonb_agg(to_jsonb(b) ORDER BY b.id)::text,'')) FROM gcmb.bill b WHERE vat_snapshot IS NULL;"))
        # Existing deposit and refund flows must apply VAT before consuming the deposit.
        for covered in (False,True):
            options=reception.request('GET','/reception/booking-options')
            start=(datetime.now(timezone(timedelta(hours=7)))+timedelta(minutes=10)).replace(second=0,microsecond=0)
            schedule={'roomTypeId':room['roomTypeId'],'plannedStart':start.isoformat(),
                'plannedEnd':(start+timedelta(minutes=60)).isoformat(),'pricingMode':'HOURLY'}
            available=reception.request('GET','/reception/availability',query=schedule)
            required=available['quote']['depositRequired']
            reservation=reception.request('POST','/reception/bookings',{**schedule,
                'contactName':'Mô phỏng cọc và VAT','contactPhone':'0900000002','guestCount':1,
                'channel':'ZALO','paymentMethod':'CASH','depositAmount':required})
            deposit_booking=reservation['booking']['id']
            reception.request('POST',f'/reception/bookings/{deposit_booking}/check-in',{'roomId':room['id']})
            cp=f'/reception/bookings/{deposit_booking}/checkout'
            dq=reception.request('GET',cp)
            fee=1000 if covered else max(100000,int(required)*2)
            body={'quotedAt':dq['checkoutAt'],'quoteToken':dq['quoteToken'],'vatProfiles':{},
                'surcharges':[{'reason':'Dịch vụ thử với cọc','amount':fee,'taxProfile':'FEE_SERVICE'}]}
            vq=reception.request('POST',cp+'/vat-quote',body)
            deposit_bill=reception.request('POST',cp,{**body,'inspected':True,'overtimeConfirmed':True,
                'unservedConfirmed':True,'overtimeAmount':dq['overtimeAmount'],'payableAmount':vq['payableAmount']})
            check('VAT is calculated before deposit application ('+str(covered)+')',
                required>0 and deposit_bill['depositApplied']==min(required,deposit_bill['amount'])
                and deposit_bill['remaining']==vq['payableAmount'])
            dp=f"/reception/bills/{deposit_bill['id']}"
            if deposit_bill['remaining']>0:
                reception.request('POST',dp+'/payment-plan',{'method':'CASH','cashTendered':deposit_bill['remaining']})
            completed=reception.request('POST',dp+'/complete')
            check('Deposit checkout settles without charging the deposit again ('+str(covered)+')',
                completed['status']=='SETTLED' and completed['remaining']==0
                and completed['paid']+completed['depositApplied']==completed['amount']+completed['roundingAdjustment'])
            if covered:
                check('Excess deposit produces the existing refund request after VAT',
                    completed['depositRefundAmount']==required-completed['amount']
                    and completed['depositRefundStatus']=='REQUESTED')
        def payment_state():
            return db.sql("SELECT md5(json_build_object('bill',(SELECT row_to_json(b) FROM gcmb.bill b WHERE id="+literal(bill)+"::uuid),"
              "'payments',(SELECT json_agg(p ORDER BY p.id) FROM gcmb.payment p WHERE bill_id="+literal(bill)+"::uuid),"
              "'deposit',(SELECT json_agg(d ORDER BY d.id) FROM gcmb.deposit_entry d WHERE bill_id="+literal(bill)+"::uuid))::text);")
        payment_before=payment_state()
        buyer={'buyerName':'Mô phỏng meInvoice','taxCode':'0100000000','buyerAddress':'Địa chỉ thử',
            'contactEmail':'buyer@example.invalid','note':'Chỉ dữ liệu thử trong database validation'}
        reception.request('POST',f'/reception/tax-invoices/{booking}',{**buyer,'taxCode':''},expected=(400,))
        check('Buyer tax identifier is required',True)
        detail=reception.request('POST',f'/reception/tax-invoices/{booking}',buyer)
        check('Request can still be inserted through schema39 view',detail['request']['status']=='REQUESTED')
        detail=accountant.request('PUT',f'/accounting/tax-invoices/{booking}/buyer',
            {**buyer,'version':detail['request']['version'],'buyerAddress':'Địa chỉ đã đối chiếu'})
        check('Accountant can correct buyer data before issuing',detail['request']['buyerAddress']=='Địa chỉ đã đối chiếu')
        templates=accountant.request('GET',f'/accounting/tax-invoices/{booking}/meinvoice/templates')
        payload={'version':detail['request']['version'],'series':templates[0]['InvSeries'],
            'invoiceDate':datetime.now(timezone(timedelta(hours=7))).date().isoformat(),
            'vatRates':{}}
        path=f'/accounting/tax-invoices/{booking}/meinvoice'
        denied=dict(payload);denied['vatRates']={str(detail['bill']['lines'][0]['id']):'10%'}
        accountant.request('POST',path+'/preview',denied,expected=(400,));check('Changing tax rates after collection is rejected',True)
        reception.request('POST',path+'/preview',payload,expected=(403,));check('Reception cannot issue',True)
        preview=accountant.request('POST',path+'/preview',payload)
        accountant.request('POST',path+'/template-preview',{**payload,'previewHash':preview['previewHash']},expected=(409,))
        check('Provider template preview requires a connected MISA Sandbox',True)
        accountant.request('GET',path+'/sample',expected=(409,))
        check('The frozen sample is available only after simulated issuance',True)
        check('Preview reconciles with full settled bill',preview['mock'] and preview['payload']['TotalAmountOC']+tax['nonInvoiceAmount']==detail['bill']['amount'])
        check('GTGT separates the booking contact, buyer details, net and VAT',preview['payload']['BuyerFullName']==detail['customer']
            and preview['payload']['BuyerTaxCode']==buyer['taxCode'] and preview['payload']['BuyerAddress']=='Địa chỉ đã đối chiếu'
            and preview['payload']['TotalVATAmountOC']==tax['totalVatAmount']
            and preview['payload']['TotalAmountWithoutVATOC']+preview['payload']['TotalVATAmountOC']==preview['payload']['TotalAmountOC'])
        check('Preview includes amount in words',bool(preview['payload'].get('TotalAmountInWords')))
        check('MISA template fields include room code, stay dates and units',
            preview['payload']['RoomNo']==detail['bill']['room'].split(' · ')[0]
            and preview['payload']['CheckIn']==detail['bill']['checkInDate']
            and preview['payload']['CheckOut']==detail['bill']['checkOutDate']
            and all(row['UnitName'] for row in preview['payload']['InvoiceDetail']))
        check('Cash compensation excluded from VAT invoice',len(preview['payload']['InvoiceDetail'])==len(detail['bill']['lines'])-1)
        if old_booking:
            old_request=reception.request('GET',f'/reception/tax-invoices/{old_booking}')
            if not old_request.get('request'):
                old_request=reception.request('POST',f'/reception/tax-invoices/{old_booking}',{**buyer,'buyerName':'Bill lịch sử mô phỏng'})
            accountant.request('POST',f'/accounting/tax-invoices/{old_booking}/meinvoice/preview',{**payload,'version':old_request['request']['version']},expected=(400,))
            check('Legacy bills cannot be retroactively taxed or issued by new flow',True)
        submit={**payload,'confirmed':False,'previewHash':preview['previewHash']}
        accountant.request('POST',path+'/issue',submit,expected=(400,));check('Explicit confirmation required',True)
        submit['confirmed']=True
        accountant.request('POST',path+'/issue',{**submit,'previewHash':'bad'},expected=(409,));check('Changed preview rejected',True)
        def publish(_): return client(tokens['ACCOUNTANT']).request('POST',path+'/issue',submit,expected=(200,409))
        with ThreadPoolExecutor(max_workers=2) as pool: results=list(pool.map(publish,range(2)))
        issued=accountant.request('POST',path+'/issue',submit)
        state=issued['request']['eInvoice']
        check('Mock result cannot be mistaken for a legal invoice',state['state']=='SIMULATED' and state['invoiceNumber'].startswith('MOCK-') and issued['request']['status']=='PREPARING')
        sample=accountant.request('GET',path+'/sample').decode('utf-8')
        reception_sample=reception.request('GET',f'/reception/tax-invoices/{booking}/meinvoice/sample').decode('utf-8')
        manager.request('GET',path+'/sample',expected=(403,))
        check('The HTML invoice sample renders buyer data and frozen figures for the two scoped roles',sample==reception_sample
            and 'MẪU MÔ PHỎNG GCMB' in sample and state['invoiceNumber'] in sample and buyer['taxCode'] in sample
            and 'Tiền hàng chưa VAT' in sample and 'Tiền VAT' in sample and 'Tổng thanh toán' in sample)
        claims=int(db.sql("SELECT count(*) FROM gcmb.audit_event WHERE entity_id="+literal(booking)+"::uuid AND action='REQUEST_MEINVOICE_ISSUE';"))
        check('Concurrent and repeated submission has only one claim',claims==1)
        email={'version':issued['request']['version'],'recipientName':detail['customer'],
            'recipientEmail':'receipt@example.invalid','confirmed':True}
        reception.request('POST',path+'/send-email',email,expected=(403,))
        accountant.request('POST',path+'/send-email',{**email,'confirmed':False},expected=(400,))
        check('Delivery requires an accountant and explicit confirmation',True)
        delivered=accountant.request('POST',path+'/send-email',email)
        repeat=accountant.request('POST',path+'/send-email',email)
        delivery=delivered['request']['eInvoice']['delivery']
        check('Local email simulation is idempotent and does not mark a real invoice delivered',delivery['status']=='SIMULATED'
            and delivery['environment']=='local' and delivered['request']['status']=='PREPARING'
            and repeat['request']['version']==delivered['request']['version'])
        check('Email simulation preserves the issued sample',accountant.request('GET',path+'/sample').decode('utf-8')==sample)
        accountant.request('PUT',f'/accounting/tax-invoices/{booking}/buyer',
            {**buyer,'version':delivered['request']['version']},expected=(409,))
        check('Buyer details are frozen after issuing',True)
        if args.sample_email:
            sample_email={**email,'version':delivered['request']['version'],'recipientEmail':'sample-inbox@example.invalid'}
            reception.request('POST',path+'/sample-email',sample_email,expected=(403,))
            accountant.request('POST',path+'/sample-email',{**sample_email,'confirmed':False},expected=(400,))
            sent_sample=accountant.request('POST',path+'/sample-email',sample_email)
            same_sample=accountant.request('POST',path+'/sample-email',sample_email)
            sample_status=sent_sample['request']['eInvoice']['sampleDelivery']
            check('SMTP accepts the actual sample after prior simulation and sends only once',sample_status['status']=='SMTP_ACCEPTED'
                and sample_status['recipientEmail']==sample_email['recipientEmail']
                and sent_sample['request']['version']==same_sample['request']['version']
                and sent_sample['request']['eInvoice']['delivery']['status']=='SIMULATED'
                and sent_sample['request']['status']=='PREPARING')
            delivered=sent_sample
        issued=delivered
        accountant.request('PUT',f'/accounting/tax-invoices/{booking}',{'version':issued['request']['version'],'status':'DELIVERED','deliveryResult':'EMAIL'},expected=(409,))
        check('Mock cannot be manually marked delivered as a real invoice',True)
        reception.request('POST',f'/reception/tax-invoices/{booking}/meinvoice/view',{},expected=(409,))
        check('Mock cannot download a real tax invoice PDF',True)
        check('Bill payments and applied deposits unchanged',payment_before==payment_state())
        check('Account password hashes unchanged',before_passwords==db.password_state())
        check('Schema still has39 physical tables',db.sql("SELECT count(*) FROM pg_tables WHERE schemaname IN ('gcmb','gcmb_store');")=='39')
        report={'mode':'MOCK','database':DATABASE,'backendPort':18059,'bookingId':booking,
            'cases':cases,'passed':sum(c['passed'] for c in cases),'total':len(cases),'success':all(c['passed'] for c in cases)}
        (LAB/'meinvoice-api-verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
        if args.keep_ui_session:
            PRIVATE.write_text(json.dumps({'token':tokens['ACCOUNTANT'],'sessionId':identifiers['ACCOUNTANT'],
                'bookingId':booking,'expiresInMinutes':20}),encoding='utf-8')
        print(f"meInvoice MOCK APIs: {report['passed']}/{report['total']}; no production data or MISA calls.")
    finally:
        retained=identifiers.get('ACCOUNTANT') if args.keep_ui_session and PRIVATE.exists() else None
        removing=[identifier for identifier in sessions if identifier!=retained]
        if removing: db.sql('DELETE FROM gcmb.auth_token WHERE id IN ('+','.join(literal(x)+'::uuid' for x in removing)+");",write=True)

if __name__=='__main__':main()
