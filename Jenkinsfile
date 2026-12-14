pipeline {
    agent any

    tools {
        jdk 'JDK21'
        maven 'Maven'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
    }

    stages {
        stage('Start local Restful Booker API') {
            steps {
                timeout(time: 15, unit: 'MINUTES') {
                    bat 'powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File ".\\scripts\\start-rbp-booking.ps1"'
                }
            }
        }

        stage('Run API and database tests') {
            steps {
                bat 'mvn -B clean verify'
            }
        }
    }

    post {
        always {
            bat 'powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File ".\\scripts\\stop-rbp-booking.ps1"'

            junit testResults: 'target/surefire-reports/*.xml,target/failsafe-reports/*.xml',
                  allowEmptyResults: true

            script {
                if (fileExists('target/allure-results')) {
                    allure includeProperties: false,
                           jdk: 'JDK21',
                           results: [[path: 'target/allure-results']]
                } else {
                    echo 'No Allure results were generated.'
                }
            }

            archiveArtifacts artifacts: 'target/failsafe-reports/**,target/allure-results/**',
                             allowEmptyArchive: true
        }
    }
}
