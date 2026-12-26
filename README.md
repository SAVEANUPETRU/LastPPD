Transport Route Planning System

Requirements
- Java 17 or newer
- Bash for test.sh (Git Bash on Windows)
- free port 5000

Run (from the folder with the .java files and test.sh)
- compile: javac *.java
- server: java Server 4 5 60 4
- client (second terminal): java Client 10
- tests: bash test.sh

Server parameters, in order
- number of threads P
- audit interval (seconds)
- server run time (seconds)
- time to confirm a reservation (seconds)

Client parameter
- number of clients C

Output
- trips.txt - orders and their status changes
- contracts.txt - confirmed contracts
- cancellations.txt - cancelled reservations
- audit_5s.txt - audit report (name follows the interval)
- documentation.txt, result_*.txt, client_*.log - created by test.sh

The three record files are reset each time the server starts.