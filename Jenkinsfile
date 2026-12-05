pipeline {
  agent any

  options {
    timestamps()
    timeout(time: 45, unit: 'MINUTES')
    disableConcurrentBuilds()
    buildDiscarder(logRotator(numToKeepStr: '20'))
  }

  triggers {
    pollSCM('H/5 * * * *')
  }

  tools {
    jdk 'JDK 21'
  }

  stages {
    stage('Checkout') {
      steps {
        sh '''
          TARGET_REPO="${REPO_URL:-https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System.git}"
          TARGET_BRANCH="${BRANCH_NAME:-main}"
          if [ ! -d .git ]; then
            rm -rf ./* ./.[!.]* 2>/dev/null || true
            GIT_DEFAULT_HASH=sha256 git clone --branch "${TARGET_BRANCH}" --single-branch "${TARGET_REPO}" .
          else
            git remote set-url origin "${TARGET_REPO}"
            git fetch origin "${TARGET_BRANCH}"
            git checkout -B "${TARGET_BRANCH}" FETCH_HEAD
            git reset --hard FETCH_HEAD
          fi
        '''
      }
    }

    stage('Verify tooling') {
      steps {
        sh 'java -version'
        dir('backend') {
          sh 'chmod +x mvnw && ./mvnw -B -ntp -v'
        }
        sh '''
          bash -c 'echo > /dev/tcp/postgres/5432'
          curl -fsS http://sonarqube:9000/api/system/status | grep -q '"status":"UP"'
          curl -fsS http://artifactory:8082/artifactory/api/system/ping | grep -q 'OK'
        '''
      }
    }

    stage('Build') {
      steps {
        dir('backend') {
          sh './mvnw -B -ntp clean compile'
        }
      }
    }

    stage('Unit tests') {
      steps {
        dir('backend') {
          sh './mvnw -B -ntp test'
        }
      }
    }

    stage('Integration tests & coverage check') {
      steps {
        dir('backend') {
          withCredentials([
            usernamePassword(
              credentialsId: 'fraud-test-db',
              usernameVariable: 'SPRING_DATASOURCE_USERNAME',
              passwordVariable: 'SPRING_DATASOURCE_PASSWORD'
            )
          ]) {
            withEnv(['SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/frauddb_test']) {
              sh './mvnw -B -ntp verify -DskipUnitTests=true'
            }
          }
        }
      }
    }

    stage('Coverage & test reports') {
      steps {
        sh '''
          test -f backend/target/site/jacoco/jacoco.xml
          ls backend/target/surefire-reports/*.xml >/dev/null
          ls backend/target/failsafe-reports/*.xml >/dev/null
        '''
      }
    }

    stage('SonarQube analysis') {
      when {
        expression { return env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' }
      }
      steps {
        dir('backend') {
          withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
            withSonarQubeEnv('SonarQube') {
              sh './mvnw -B -ntp sonar:sonar -Dsonar.host.url="${SONAR_HOST_URL}" -Dsonar.token="${SONAR_TOKEN}"'
            }
          }
        }
      }
    }

    stage('Quality Gate') {
      when {
        expression { return env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' }
      }
      steps {
        sleep time: 10, unit: 'SECONDS'
        timeout(time: 10, unit: 'MINUTES') {
          waitForQualityGate abortPipeline: true, credentialsId: 'sonar-token'
        }
      }
    }

    stage('Package') {
      steps {
        dir('backend') {
          sh '''
            ./mvnw -B -ntp -DskipTests -DskipITs -DskipUnitTests=true -Djacoco.skip=true package
            sha256sum target/fraud-detection-backend-1.0.0-SNAPSHOT.jar > target/fraud-detection-backend-1.0.0-SNAPSHOT.jar.sha256
          '''
        }
      }
    }

    stage('Publish to Artifactory') {
      when {
        expression { return env.BRANCH_NAME == null || env.BRANCH_NAME == 'main' }
      }
      steps {
        dir('backend') {
          withCredentials([
            usernamePassword(
              credentialsId: 'artifactory-credentials',
              usernameVariable: 'ARTIFACTORY_USER',
              passwordVariable: 'ARTIFACTORY_PASSWORD'
            )
          ]) {
            sh './mvnw -B -ntp -s ../infra/jenkins/maven-settings.xml -DskipTests -DskipITs -DskipUnitTests=true -Djacoco.skip=true -Dartifactory.url=http://artifactory:8082/artifactory deploy'
          }
        }
      }
    }

    stage('Frontend CI (optional)') {
      steps {
        catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
          dir('frontend') {
            sh '''
              node -v
              npm -v
              npm ci
              npm run lint
              npm run build
              npm test
            '''
          }
        }
      }
    }
  }

  post {
    always {
      junit allowEmptyResults: true, testResults: 'backend/target/surefire-reports/*.xml,backend/target/failsafe-reports/*.xml'
      jacoco(
        execPattern: 'backend/target/jacoco.exec',
        classPattern: 'backend/target/classes',
        sourcePattern: 'backend/src/main/java',
        exclusionPattern: '**/FraudDetectionApplication.class,**/dto/**,**/package-info.class'
      )
      archiveArtifacts artifacts: 'backend/target/*.jar,backend/target/*.sha256,backend/target/site/jacoco/**,backend/target/surefire-reports/*.xml,backend/target/failsafe-reports/*.xml', allowEmptyArchive: true
    }
    failure {
      echo 'Pipeline failed. Inspect stage logs above for compilation, test, or coverage errors.'
    }
  }
}
