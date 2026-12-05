"""Writes made-up sample data (today's dates) for the desktop smoke test. Not real people."""
import json, datetime, uuid
t = datetime.date.today()
def d(days): return (t + datetime.timedelta(days=days)).isoformat()
def bday(years, days=0):
    x = t + datetime.timedelta(days=days)
    return f"{x.year - years}-{x.month:02d}-{x.day:02d}"
al = []
names = [("Sample Alumnus One", "dept-cse", 2018, bday(28)), ("Sample Alumna Two", "dept-ece", 2015, bday(31, 3)),
         ("Sample Alumnus Three", "dept-bm", 2020, bday(26, 10)), ("Sample Alumna Four", "dept-arch", 2012, None)]
for i, (n, dep, b, dob) in enumerate(names):
    al.append({"id": f"a{i}", "name": n, "registerNo": f"10{i}", "departmentId": dep, "programme": "B.Tech", "batchYear": b,
               "email": f"sample{i}@example.com", "phone": "9000000000", "dob": dob, "organisation": "Example Ltd",
               "designation": "Engineer", "city": "Bengaluru", "willingToMentor": i % 2 == 0, "expertise": "Data, Cloud", "updatedAt": 1})
data = {
  "alumni": al,
  "funds": [{"id": "f1", "name": "Batch 2015 Scholarship", "purpose": "Merit scholarship", "targetAmount": 1000000, "openingCorpus": 200000, "startDate": d(-300), "updatedAt": 1}],
  "contributions": [{"id": f"c{i}", "fundId": "f1", "alumniId": "a1", "donorName": "Sample Alumna Two", "amount": 25000 + i * 5000, "date": d(-30 * i), "updatedAt": 1} for i in range(6)],
  "disbursements": [{"id": "x1", "fundId": "f1", "beneficiary": "Student A", "amount": 30000, "date": d(-20), "updatedAt": 1}],
  "events": [{"id": "e1", "title": "Alumni Meet 2026", "description": "Annual get-together", "date": d(14), "time": "5:30 PM", "venue": "Main auditorium", "updatedAt": 1}],
  "opportunities": [{"id": "o1", "title": "Data Analyst", "company": "Example Ltd", "location": "Bengaluru", "lastDate": d(10), "updatedAt": 1}],
  "reports": [{"id": "r1", "eventId": "e1", "institution": "CHRIST (Deemed to be University), Bangalore", "school": "School of Engineering and Technology", "department": "Office of Alumni Relations",
    "activityType": "Alumni Event", "title": "Alumni Meet 2026", "dates": "10 Jan 2026", "time": "5:30 PM", "venue": "Main auditorium",
    "speakersJson": json.dumps([{"name": "Sample Speaker", "position": "Director", "organisation": "Example Ltd", "topic": "Careers after college"}]),
    "participantType": "Alumni", "participantCount": "120", "summary": "Sample summary", "attendanceTitle": "Alumni Meet 2026",
    "attendanceJson": json.dumps([{"category": "Alumni", "number": "120"}]), "updatedAt": 1}],
  "news": [{"id": "n1", "title": "Alumna wins design award", "body": "Sample story", "category": "Achievement", "alumniId": "a3", "date": d(-2), "updatedAt": 1}],
}
print(json.dumps(data))
