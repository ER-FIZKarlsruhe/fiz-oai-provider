$(document).ready(function() {
	$('textarea').each(function() {
		var $this = $(this);
		$(this).css("width", '100%');

		// The stylesheet writes the metadata as text, so the text content is the XML to show
		var rawXml = $this.text().trim();
		$this.val(rawXml);

		var ta = $(this);
		ta.css("display", 'none');
		autosize(ta);
		ta.css("display", 'block');

		// Call the update method to recalculate the size:
		autosize.update(ta);
	});

});