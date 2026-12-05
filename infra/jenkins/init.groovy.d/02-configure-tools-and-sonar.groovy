import hudson.model.JDK
import hudson.plugins.sonar.SonarGlobalConfiguration
import hudson.plugins.sonar.SonarInstallation
import hudson.plugins.sonar.model.TriggersConfig
import jenkins.model.Jenkins

def instance = Jenkins.get()

// Register JDK 21 tool pointing to the container's Temurin 21 installation (TECH_RULES §15.1)
def jdkDescriptor = instance.getDescriptorByType(JDK.DescriptorImpl.class)
def existingJdks = jdkDescriptor.getInstallations().findAll { it.name != 'JDK 21' }
def jdk21Home = System.getenv('JAVA_HOME') ?: '/opt/java/openjdk'
existingJdks.add(new JDK('JDK 21', jdk21Home))
jdkDescriptor.setInstallations(existingJdks as JDK[])
jdkDescriptor.save()

// Register SonarQube server installation (TECH_RULES §14 & §15.1)
def sonarConfig = instance.getDescriptorByType(SonarGlobalConfiguration.class)
if (sonarConfig != null) {
    def sonarInstall = new SonarInstallation(
            'SonarQube',
            'http://sonarqube:9000',
            'sonar-token',
            null,
            null,
            '',
            '',
            '',
            new TriggersConfig()
    )
    def credField = SonarInstallation.class.getDeclaredField('credentialsId')
    credField.setAccessible(true)
    credField.set(sonarInstall, 'sonar-token')
    sonarConfig.setInstallations(sonarInstall)
    sonarConfig.setBuildWrapperEnabled(false)
    sonarConfig.save()
}

instance.save()
