import org.apache.kerby.kerberos.kerb.KrbException;
import org.apache.kerby.kerberos.kerb.identity.backend.MemoryIdentityBackend;
import org.apache.kerby.kerberos.kerb.request.KdcClientRequest;
import org.apache.kerby.kerberos.kerb.type.ad.AuthorizationData;
import org.apache.kerby.kerberos.kerb.type.base.KrbMessageType;
import org.apache.kerby.kerberos.kerb.type.ticket.EncTicketPart;
import org.apache.kerby.kerberos.kerb.type.ticket.TicketFlag;

/** Kerby answers a request to hand a ticket on without marking it so, and the JDK's client refuses the answer. */
public class ForwardingBackend extends MemoryIdentityBackend {
    @Override
    public AuthorizationData getIdentityAuthorizationData(KdcClientRequest request, EncTicketPart ticket) throws KrbException {
        if (request.getMsgType() == KrbMessageType.TGS_REQ
                && (request.getServerEntry().getPrincipalName().startsWith("krbtgt/")
                        || request.getTgt().getEncPart().getFlags().isFlagSet(TicketFlag.FORWARDED))) {
            ticket.getFlags().setFlag(TicketFlag.FORWARDED);
        }
        return super.getIdentityAuthorizationData(request, ticket);
    }
}
