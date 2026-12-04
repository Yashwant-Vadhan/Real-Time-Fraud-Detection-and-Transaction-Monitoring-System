import jenkins.model.*
import hudson.security.*

def instance = Jenkins.get()
def env = System.getenv()
def adminUser = env['JENKINS_ADMIN_USER']
def adminPass = env['JENKINS_ADMIN_PASSWORD']

if (adminUser && adminPass && !(instance.getSecurityRealm() instanceof HudsonPrivateSecurityRealm)) {
    def realm = new HudsonPrivateSecurityRealm(false)
    realm.createAccount(adminUser, adminPass)
    instance.setSecurityRealm(realm)

    def strategy = new FullControlOnceLoggedInAuthorizationStrategy()
    strategy.setAllowAnonymousRead(false)
    instance.setAuthorizationStrategy(strategy)
    instance.save()
}
