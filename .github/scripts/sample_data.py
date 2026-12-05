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
items = [{"id": "meta-e1", "eventId": "e1", "kind": "META", "data": json.dumps({"capacity": "150", "fee": "500"}), "updatedAt": 1}]
for i, (n, st) in enumerate([("Sample Alumnus One", "Attended"), ("Sample Alumna Two", "Confirmed"), ("Sample Guest Three", "Registered"), ("Sample Alumna Four", "Waitlisted")]):
    items.append({"id": f"g{i}", "eventId": "e1", "kind": "REG", "title": n, "email": f"sample{i}@example.com", "phone": "9000000000", "alumniId": f"a{i}" if i != 2 else "",
                  "category": "Google Form" if i % 2 else "In-app", "status": st, "code": f"TK{i}AB2", "date": d(-5 + i), "time": "17:40" if st == "Attended" else "", "updatedAt": 1})
items += [
  {"id": "b1", "eventId": "e1", "kind": "BUDGET", "title": "Dinner", "category": "Food & refreshments", "amount": 60000, "updatedAt": 1},
  {"id": "b2", "eventId": "e1", "kind": "BUDGET", "title": "Flex banners", "category": "Printing & publicity", "amount": 8000, "updatedAt": 1},
  {"id": "x1", "eventId": "e1", "kind": "EXPENSE", "title": "Banner printing", "category": "Printing & publicity", "amount": 7200, "status": "Paid", "date": d(-3), "updatedAt": 1},
  {"id": "sp1", "eventId": "e1", "kind": "SPONSOR", "title": "Example Ltd", "category": "Co-sponsor", "amount": 50000, "amount2": 25000, "status": "Confirmed", "updatedAt": 1},
  {"id": "s1", "eventId": "e1", "kind": "SESSION", "title": "Welcome address", "category": "Welcome / inauguration", "time": "5:30 PM", "endTime": "5:45 PM", "amount": 15, "sortOrder": 0, "updatedAt": 1},
  {"id": "s2", "eventId": "e1", "kind": "SESSION", "title": "Careers after college", "category": "Speaker session", "person": "Sample Speaker", "time": "5:45 PM", "endTime": "6:30 PM", "amount": 45, "sortOrder": 1, "updatedAt": 1},
  {"id": "s3", "eventId": "e1", "kind": "SESSION", "title": "Networking dinner", "category": "Networking", "time": "6:30 PM", "endTime": "8:00 PM", "amount": 90, "sortOrder": 2, "updatedAt": 1},
  {"id": "t1", "eventId": "e1", "kind": "TASK", "title": "Confirm caterer", "person": "Office", "date": d(3), "category": "High", "status": "In progress", "updatedAt": 1},
  {"id": "t2", "eventId": "e1", "kind": "TASK", "title": "Print name tags", "person": "Volunteer team", "date": d(10), "category": "Normal", "status": "To do", "updatedAt": 1},
  {"id": "v1", "eventId": "e1", "kind": "VENUE", "title": "Main auditorium", "amount": 400, "status": "Booked", "updatedAt": 1},
  {"id": "f1", "eventId": "e1", "kind": "FEEDBACK", "title": "Sample", "amount": 5, "notes": "Wonderful networking evening", "updatedAt": 1},
]
data["eventItems"] = items
print(json.dumps(data))
